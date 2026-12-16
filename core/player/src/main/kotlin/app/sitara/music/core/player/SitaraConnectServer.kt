package app.sitara.music.core.player

import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ConnectQueueItem(val index: Int, val title: String, val artist: String, val durationMs: Long = 0L)
data class ConnectState(
    val trackTitle: String? = null, val artist: String? = null, val album: String? = null, val positionMs: Long = 0L, val durationMs: Long = 0L,
    val isPlaying: Boolean = false, val shuffled: Boolean = false, val repeatMode: String = "OFF", val liked: Boolean = false,
    val upNext: List<ConnectQueueItem> = emptyList(), val activeLyricLine: String? = null, val artworkUrl: String? = null,
    val guestsCount: Int = 0,
)
data class ConnectQueueAddRequest(val query: String, val title: String? = null, val artist: String? = null, val guest: String? = null)
data class ConnectServerStatus(val running: Boolean = false, val host: String? = null, val port: Int = -1, val pin: String? = null) { val url get() = if (running && host != null && port > 0) "http://$host:$port" else null }
fun interface ConnectStateProvider { fun currentState(): ConnectState }
fun interface ConnectCommandHandler { fun onCommand(command: ConnectCommand) }
fun interface ConnectQueueAddHandler { fun onAddToQueue(request: ConnectQueueAddRequest): Boolean }
sealed interface ConnectCommand {
    data object TogglePlay : ConnectCommand; data object Next : ConnectCommand; data object Previous : ConnectCommand; data object ToggleShuffle : ConnectCommand
    data object CycleRepeat : ConnectCommand; data object ToggleLike : ConnectCommand; data class Seek(val positionMs: Long) : ConnectCommand; data class PlayQueueIndex(val index: Int) : ConnectCommand
}

class SitaraConnectServer(
    private val stateProvider: ConnectStateProvider, private val commandHandler: ConnectCommandHandler,
    private val bindAddress: InetAddress = InetAddress.getLoopbackAddress(), private val port: Int = DEFAULT_PORT, pin: String? = null,
    private val queueAddHandler: ConnectQueueAddHandler? = null, private val clock: () -> Long = System::currentTimeMillis,
) : AutoCloseable {
    val pin: String = pin?.also { require(it.length == PIN_LENGTH && it.all { c -> c in '0'..'9' }) { "PIN must be $PIN_LENGTH digits" } } ?: generatePin()
    private val pinBytes = this.pin.toByteArray(); private val lock = Any(); private val running = AtomicBoolean(false)
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>(); private val jamGuests = ConcurrentHashMap<String, Long>()
    @Volatile private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null; private var workers: ExecutorService? = null
    private val _status = MutableStateFlow(ConnectServerStatus()); val status: StateFlow<ConnectServerStatus> = _status.asStateFlow()
    val boundPort get() = serverSocket?.takeIf { !it.isClosed }?.localPort ?: -1; val isRunning get() = running.get()

    fun start() = synchronized(lock) {
        if (running.get()) return; val socket = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(bindAddress, port), 16) }; val ids = AtomicInteger(1)
        val pool = ThreadPoolExecutor(2, 8, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(32)) { Thread(it, "sitara-connect-${ids.getAndIncrement()}").apply { isDaemon = true } }
        serverSocket = socket; workers = pool; running.set(true)
        _status.value = ConnectServerStatus(true, if (bindAddress.isAnyLocalAddress) localIpv4Address() ?: bindAddress.hostAddress else bindAddress.hostAddress, socket.localPort, pin)
        acceptThread = Thread({ acceptLoop(socket, pool) }, "sitara-connect-accept").apply { isDaemon = true; start() }
    }
    fun stop() {
        val (sock, thread, pool) = synchronized(lock) { if (!running.getAndSet(false) && serverSocket == null) return; Triple(serverSocket, acceptThread, workers).also { serverSocket = null; acceptThread = null; workers = null; _status.value = ConnectServerStatus() } }
        runCatching { sock?.close() }; activeSockets.forEach { runCatching { it.close() } }; activeSockets.clear(); jamGuests.clear(); pool?.shutdownNow(); runCatching { thread?.join(2_000L) }; runCatching { pool?.awaitTermination(2_000L, TimeUnit.MILLISECONDS) }
    }
    override fun close() = stop()

    private fun acceptLoop(server: ServerSocket, pool: ExecutorService) {
        while (running.get() && !server.isClosed) {
            val client = try { server.accept() } catch (_: SocketException) { break } catch (_: IOException) { if (!running.get()) break else continue }
            if (!running.get()) { runCatching { client.close() }; break }; activeSockets += client
            try { pool.execute { handleClient(client) } } catch (_: RejectedExecutionException) { activeSockets -= client; runCatching { writeJson(client.getOutputStream(), 503, "Service Unavailable", """{"error":"server_busy"}""") }; runCatching { client.close() } }
        }
    }
    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 5_000
            val input = socket.getInputStream()
            val out = socket.getOutputStream()
            when (val p = parseReq(input) ?: return) {
                is Parse.Err -> {
                    writeJson(out, p.st, p.rsn, """{"error":"${esc(p.code)}"}""")
                    runCatching { socket.shutdownOutput() }
                    runCatching {
                        val s = ByteArray(1024)
                        var r = 65_536
                        while (r > 0 && input.available() > 0) {
                            val n = input.read(s, 0, minOf(s.size, r))
                            if (n <= 0) break
                            r -= n
                        }
                    }
                }
                is Parse.Req -> {
                    route(p, socket.inetAddress?.hostAddress ?: "guest", out)
                    runCatching { socket.shutdownOutput() }
                }
            }
        } catch (_: IOException) {
        } finally {
            activeSockets -= socket
            runCatching { socket.close() }
        }
    }

    private fun route(r: Parse.Req, remoteHost: String, out: OutputStream) = when (r.path) {
        "/" -> if (r.method != "GET") err405(out, "GET") else writeResp(out, 200, "OK", "text/html; charset=utf-8", REMOTE_HTML, "Content-Security-Policy" to REMOTE_CSP)
        "/api/health" -> if (r.method != "GET") err405(out, "GET") else writeJson(out, 200, "OK", """{"app":"sitara","protocol":1}""")
        "/api/state" -> when { r.method != "GET" -> err405(out, "GET"); !authed(r.h) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}"""); else -> runCatching { stateJson(stateProvider.currentState()) }.fold({ writeJson(out, 200, "OK", it) }, { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") }) }
        "/api/jam" -> when {
            r.method != "GET" -> err405(out, "GET")
            !authed(r.h) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}""")
            else -> runCatching {
                val now = clock()
                val guestKey = r.h["x-sitara-guest"]?.trim()?.takeIf { it.isNotEmpty() }?.let { "guest:${it.lowercase(Locale.ROOT)}" } ?: "ip:$remoteHost"
                jamGuests[guestKey] = now
                jamGuests.entries.removeIf { now - it.value > GUEST_TTL_MS }
                val st = stateProvider.currentState()
                jamJson(st, now, maxOf(st.guestsCount, jamGuests.size))
            }.fold({ writeJson(out, 200, "OK", it) }, { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") })
        }
        "/api/command" -> when {
            r.method != "POST" -> err405(out, "POST"); !authed(r.h) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}""")
            else -> cmdOf(r.body)?.let { c -> runCatching { commandHandler.onCommand(c) }.fold({ writeJson(out, 200, "OK", """{"ok":true}""") }, { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") }) } ?: writeJson(out, 400, "Bad Request", """{"error":"invalid_command"}""")
        }
        "/api/queue/add" -> when {
            r.method != "POST" -> err405(out, "POST")
            !authed(r.h) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}""")
            else -> queueAddOf(r.body)?.let { req ->
                val handler = queueAddHandler
                if (handler == null) {
                    writeJson(out, 501, "Not Implemented", """{"error":"queue_add_unavailable"}""")
                } else {
                    runCatching { handler.onAddToQueue(req) }.fold(
                        { accepted ->
                            if (accepted) {
                                req.guest?.let { g -> jamGuests["guest:${g.lowercase(Locale.ROOT)}"] = clock() }
                                writeJson(out, 200, "OK", """{"ok":true,"query":"${esc(req.query)}"}""")
                            } else {
                                writeJson(out, 422, "Unprocessable Content", """{"error":"queue_add_rejected"}""")
                            }
                        },
                        { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") },
                    )
                }
            } ?: writeJson(out, 400, "Bad Request", """{"error":"invalid_queue_request"}""")
        }
        else -> writeJson(out, 404, "Not Found", """{"error":"not_found"}""")
    }

    private fun authed(h: Map<String, String>) = h["x-sitara-pin"]?.let { MessageDigest.isEqual(pinBytes, it.toByteArray()) } == true
    private fun err405(out: OutputStream, allow: String) = writeJson(out, 405, "Method Not Allowed", """{"error":"method_not_allowed"}""", "Allow" to allow)
    private fun writeJson(out: OutputStream, st: Int, r: String, b: String, extra: Pair<String, String>? = null) = writeResp(out, st, r, "application/json; charset=utf-8", b, extra)
    private fun writeResp(out: OutputStream, st: Int, rsn: String, ct: String, body: String, extra: Pair<String, String>? = null) {
        val bytes = body.toByteArray(); val head = "HTTP/1.1 $st $rsn\r\nContent-Type: $ct\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\n" + (extra?.let { "${it.first}: ${it.second}\r\n" } ?: "") + "\r\n"
        out.write(head.toByteArray(Charsets.US_ASCII)); out.write(bytes); out.flush()
    }
    private sealed interface Parse { class Req(val method: String, val path: String, val h: Map<String, String>, val body: ByteArray) : Parse; class Err(val st: Int, val rsn: String, val code: String) : Parse }
    private fun bad(c: String) = Parse.Err(400, "Bad Request", c)

    private fun parseReq(input: InputStream): Parse? {
        val hb = readHdr(input) ?: return null; if (hb.size > 8192) return Parse.Err(431, "Request Header Fields Too Large", "headers_too_large")
        val lines = hb.toString(Charsets.ISO_8859_1).split("\r\n"); val p = lines.firstOrNull()?.takeIf { it.isNotEmpty() }?.split(' ') ?: return bad("malformed_request_line")
        if (p.size != 3) return bad("malformed_request_line"); val (m, t, v) = p
        if (m.isEmpty() || !m.all { it in 'A'..'Z' }) return bad("invalid_method"); if (!t.startsWith("/") || t.any { it.code < 0x20 || it.code == 0x7F }) return bad("invalid_target")
        if (v != "HTTP/1.1" && v != "HTTP/1.0") return bad("unsupported_http_version")
        val h = HashMap<String, String>(); var clSeen = false; var cl = 0
        for (i in 1 until lines.size) {
            val l = lines[i].ifEmpty { continue }; val col = l.indexOf(':').takeIf { it > 0 } ?: return bad("malformed_header")
            val k = l.substring(0, col).trim().lowercase(Locale.ROOT); if (k.isEmpty() || k.any { it.code <= 0x20 }) return bad("malformed_header_name"); val valStr = l.substring(col + 1).trim()
            when (k) { "transfer-encoding" -> return bad("unsupported_transfer_encoding"); "content-length" -> { if (clSeen) return bad("duplicate_content_length"); clSeen = true; cl = valStr.toIntOrNull()?.takeIf { it >= 0 } ?: return bad("invalid_content_length"); if (cl > MAX_BODY_BYTES) return Parse.Err(413, "Payload Too Large", "payload_too_large") }; else -> h[k] = valStr }
        }
        val body = if (cl > 0) try { ByteArray(cl).also { b -> var o = 0; while (o < cl) { val n = input.read(b, o, cl - o); if (n < 0) throw EOFException(); o += n } } } catch (_: EOFException) { return bad("truncated_body") } else ByteArray(0)
        return Parse.Req(m, t.substringBefore('?'), h, body)
    }
    private fun readHdr(input: InputStream): ByteArray? { val out = ByteArrayOutputStream(512); var st = 0; while (true) { val b = input.read(); if (b < 0) return if (out.size() == 0) null else out.toByteArray(); out.write(b); if (out.size() > 8192) return out.toByteArray(); st = when { st == 0 && b == 13 -> 1; st == 1 && b == 10 -> 2; st == 2 && b == 13 -> 3; st == 3 && b == 10 -> return out.toByteArray().copyOf(out.size() - 4); b == 13 -> 1; else -> 0 } } }
    private fun stateJson(s: ConnectState) = buildString(512) {
        fun fld(k: String, v: String?) { append("\"$k\":"); if (v == null) append("null") else append('"').append(esc(v)).append('"') }
        append('{'); fld("title", s.trackTitle); append(','); fld("artist", s.artist); append(','); fld("album", s.album)
        append(",\"positionMs\":${s.positionMs.coerceAtLeast(0L)},\"durationMs\":${s.durationMs.coerceAtLeast(0L)},\"isPlaying\":${s.isPlaying},\"shuffled\":${s.shuffled},"); fld("repeatMode", s.repeatMode); append(",\"liked\":${s.liked},\"upNext\":[")
        s.upNext.forEachIndexed { i, it -> if (i > 0) append(','); append("{\"index\":${it.index},"); fld("title", it.title); append(','); fld("artist", it.artist); append(",\"durationMs\":${it.durationMs.coerceAtLeast(0L)}}") }
        append("],"); fld("activeLyricLine", s.activeLyricLine); append(','); fld("artworkUrl", s.artworkUrl); append('}')
    }
    private fun jamJson(s: ConnectState, nowMs: Long, guestsCount: Int) = buildString(512) {
        fun fld(k: String, v: String?) { append("\"$k\":"); if (v == null) append("null") else append('"').append(esc(v)).append('"') }
        append("{\"jamProtocol\":2,\"serverEpochMs\":$nowMs,\"positionMs\":${s.positionMs.coerceAtLeast(0L)},\"durationMs\":${s.durationMs.coerceAtLeast(0L)},\"isPlaying\":${s.isPlaying},")
        fld("trackTitle", s.trackTitle); append(','); fld("artist", s.artist); append(','); fld("album", s.album)
        append(','); fld("activeLyricLine", s.activeLyricLine); append(','); fld("artworkUrl", s.artworkUrl)
        append(",\"guestsCount\":${guestsCount.coerceAtLeast(0)},\"upNext\":[")
        s.upNext.forEachIndexed { i, it -> if (i > 0) append(','); append("{\"index\":${it.index},"); fld("title", it.title); append(','); fld("artist", it.artist); append(",\"durationMs\":${it.durationMs.coerceAtLeast(0L)}}") }
        append("]}")
    }
    private fun queueAddOf(body: ByteArray): ConnectQueueAddRequest? {
        val obj = body.takeIf { it.isNotEmpty() }?.let { parseObj(it.toString(Charsets.UTF_8)) } ?: return null
        val rawQuery = (obj["query"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val title = (obj["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val artist = (obj["artist"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val guest = (obj["guest"] as? String)?.trim()?.takeIf { it.isNotEmpty() }
        val query = rawQuery ?: listOfNotNull(artist, title).joinToString(" ").trim().takeIf { it.isNotEmpty() } ?: return null
        return ConnectQueueAddRequest(query = query, title = title, artist = artist, guest = guest)
    }
    private fun esc(s: String) = buildString(s.length + 8) { for (c in s) when (c) { '\\' -> append("\\\\"); '"' -> append("\\\""); '\b' -> append("\\b"); '\u000C' -> append("\\f"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t"); else -> if (c.code < 0x20) append(String.format(Locale.ROOT, "\\u%04x", c.code)) else append(c) } }
    private fun cmdOf(body: ByteArray): ConnectCommand? {
        val obj = body.takeIf { it.isNotEmpty() }?.let { parseObj(it.toString(Charsets.UTF_8)) } ?: return null
        return when (obj["command"] as? String) {
            "toggle_play" -> ConnectCommand.TogglePlay; "next" -> ConnectCommand.Next; "previous" -> ConnectCommand.Previous; "toggle_shuffle" -> ConnectCommand.ToggleShuffle
            "cycle_repeat" -> ConnectCommand.CycleRepeat; "toggle_like" -> ConnectCommand.ToggleLike; "seek" -> (obj["positionMs"] as? Long)?.takeIf { it >= 0L }?.let(ConnectCommand::Seek)
            "play_queue_index" -> (obj["index"] as? Long)?.takeIf { it in 0L..Int.MAX_VALUE }?.let { ConnectCommand.PlayQueueIndex(it.toInt()) }; else -> null
        }
    }
    private fun parseObj(src: String): Map<String, Any?>? {
        fun ws(s: Int): Int { var k = s; while (k < src.length && src[k] in " \t\r\n") k++; return k }
        fun str(s: Int): Pair<String, Int>? {
            if (s >= src.length || src[s] != '"') return null; val sb = StringBuilder(); var i = s + 1
            while (i < src.length) when (val c = src[i]) { '"' -> return sb.toString() to (i + 1); '\\' -> { if (++i >= src.length) return null; when (val e = src[i]) { '"', '\\', '/' -> sb.append(e); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t'); 'u' -> { if (i + 4 >= src.length) return null; sb.append((src.substring(i + 1, i + 5).toIntOrNull(16) ?: return null).toChar()); i += 4 }; else -> return null }; i++ }; else -> if (c.code < 0x20) return null else { sb.append(c); i++ } }; return null
        }
        fun scalar(s: Int): Pair<Any?, Int>? = src.getOrNull(s)?.let {
            when (it) { '"' -> str(s); 't' -> if (src.startsWith("true", s)) true to (s + 4) else null; 'f' -> if (src.startsWith("false", s)) false to (s + 5) else null; 'n' -> if (src.startsWith("null", s)) null to (s + 4) else null; '-', in '0'..'9' -> { var i = if (it == '-') s + 1 else s; val d0 = i; while (i < src.length && src[i] in '0'..'9') i++; if (i == d0 || (i - d0 > 1 && src[d0] == '0') || (i < src.length && src[i] in ".eE")) return null; (src.substring(s, i).toLongOrNull() ?: return null) to i }; else -> null }
        }
        var i = ws(0); if (i >= src.length || src[i] != '{') return null; i = ws(i + 1); val res = LinkedHashMap<String, Any?>()
        if (i < src.length && src[i] == '}') return if (ws(i + 1) == src.length) res else null
        while (true) { val (k, ak) = str(i) ?: return null; i = ws(ak); if (i >= src.length || src[i] != ':') return null; val (v, av) = scalar(ws(i + 1)) ?: return null; res[k] = v; i = ws(av); if (i >= src.length) return null; when (src[i]) { ',' -> i = ws(i + 1); '}' -> return if (ws(i + 1) == src.length) res else null; else -> return null } }
    }
    companion object {
        const val DEFAULT_PORT = 8742; const val PIN_LENGTH = 6; const val MAX_BODY_BYTES = 4096; const val PIN_HEADER = "X-Sitara-Pin"
        private const val GUEST_TTL_MS = 120_000L
        private const val REMOTE_CSP = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src https: http: data:;"
        private val SECURE_RANDOM = SecureRandom()
        fun generatePin() = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000))
        fun localIpv4Address() = runCatching { NetworkInterface.getNetworkInterfaces()?.asSequence()?.filter { it.isUp && !it.isLoopback }?.flatMap { it.inetAddresses.asSequence() }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }?.hostAddress }.getOrNull()
        private const val REMOTE_HTML = "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Sitara Connect</title><style>" +
            ":root{color-scheme:dark}*{box-sizing:border-box}body{margin:0;min-height:100vh;background:radial-gradient(circle at 20% 10%,rgba(245,184,65,.18),transparent 42%),radial-gradient(circle at 85% 25%,rgba(124,92,255,.16),transparent 46%),#090a0d;color:#f5f2ec;font-family:-apple-system,BlinkMacSystemFont,system-ui,sans-serif;padding:18px;display:flex;justify-content:center}" +
            ".shell{width:100%;max-width:680px}.hdr{display:flex;align-items:center;justify-content:space-between;margin:4px 0 14px}.brand{font-weight:700;font-size:1.15rem;letter-spacing:-.02em}" +
            ".pill{display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:999px;background:rgba(255,255,255,.07);border:1px solid rgba(255,255,255,.12);backdrop-filter:blur(18px);font-size:.8rem;color:#f5d58a}" +
            ".dot{width:7px;height:7px;border-radius:50%;background:#34d399;box-shadow:0 0 8px #34d399}.card{background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.12);border-radius:22px;padding:20px;margin:12px 0;backdrop-filter:blur(26px);box-shadow:0 18px 40px rgba(0,0,0,.4)}" +
            ".hidden{display:none!important}.row{display:flex;gap:10px;align-items:center;flex-wrap:wrap}.now{display:flex;gap:16px;align-items:center}.art{width:72px;height:72px;border-radius:14px;object-fit:cover;background:rgba(255,255,255,.08);flex-shrink:0}" +
            ".meta{min-width:0;flex:1}.meta h3{margin:0 0 4px;font-size:1.15rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.meta p{margin:0;color:rgba(245,242,236,.68);font-size:.9rem}" +
            ".lyric{margin:14px 0 6px;padding:10px 14px;border-radius:14px;background:rgba(245,184,65,.11);border:1px solid rgba(245,184,65,.24);color:#fde6b0;font-size:.95rem;text-align:center}" +
            ".times{display:flex;justify-content:space-between;font-size:.78rem;color:rgba(245,242,236,.58);margin:4px 0 12px}" +
            "input[type=range]{width:100%;accent-color:#f5b841}input[type=text],input[type=password]{background:rgba(255,255,255,.07);color:#f5f2ec;border:1px solid rgba(255,255,255,.14);border-radius:12px;padding:10px 12px;font-size:.95rem;outline:none;flex:1;min-width:120px}" +
            "button{background:rgba(255,255,255,.09);color:#f5f2ec;border:1px solid rgba(255,255,255,.14);border-radius:13px;padding:10px 14px;cursor:pointer;font-weight:600;transition:transform .12s}.pri{background:#f5b841;color:#110d04;border:none;font-weight:700}" +
            ".ctrls{display:grid;grid-template-columns:repeat(6,1fr);gap:8px;margin-top:8px}.qlist{list-style:none;padding:0;margin:10px 0 0;display:flex;flex-direction:column;gap:6px}.qlist li{padding:10px 12px;border-radius:12px;background:rgba(255,255,255,.04);border:1px solid rgba(255,255,255,.08);cursor:pointer;display:flex;justify-content:space-between;gap:8px;font-size:.9rem}" +
            ".muted{color:rgba(245,242,236,.55);font-size:.82rem}</style></head><body><div class=shell><div class=hdr><span class=brand>Sitara Connect</span><span id=jamBadge class='pill hidden'><span class=dot></span><span id=jamStatus>Jam v2</span></span></div>" +
            "<div id=pinGate class=card><div class=row><input id=pinInput type=password maxlength=6 placeholder='6-digit PIN'><button id=unlockBtn class=pri>Join Jam</button></div><div id=pinErr class=muted style='margin-top:8px'></div></div>" +
            "<div id=remote class=hidden><div class=card><div class=now><img id=artImg class='art hidden' alt=''><div class=meta><h3 id=trackTitle>Nothing playing</h3><p id=trackSub></p></div></div>" +
            "<div id=lyricBanner class='lyric hidden'></div><input id=scrubber type=range min=0 max=1000 value=0><div class=times><span id=posTxt>0:00</span><span id=durTxt>0:00</span></div>" +
            "<div class=ctrls><button id=shuffleBtn>Shuf</button><button id=prevBtn>Prev</button><button id=playBtn class=pri>Play</button><button id=nextBtn>Next</button><button id=repeatBtn>Rep</button><button id=likeBtn>Like</button></div></div>" +
            "<div class=card><div class=muted style='margin-bottom:8px'>Add Song to Jam</div><div class=row><input id=jamGuest type=text maxlength=40 placeholder='Your name'><input id=jamQuery type=text maxlength=180 placeholder='Song or artist...'><button id=jamAddBtn class=pri>Add</button></div><div id=jamMsg class=muted style='margin-top:8px'></div></div>" +
            "<div class=card><div class=muted>Up Next</div><ul id=queueList class=qlist></ul></div></div></div>" +
            "<script>var $=function(i){return document.getElementById(i)},pin=sessionStorage.getItem('sitara_pin')||'',jam={pos:0,dur:0,playing:false,at:0};function fmt(ms){var s=Math.max(0,Math.floor(ms/1000)),m=Math.floor(s/60);return m+':'+(s%60<10?'0':'')+(s%60)}function hdrs(){var g=$('jamGuest')?$('jamGuest').value.trim():'';var h={'Content-Type':'application/json','X-Sitara-Pin':pin};if(g)h['X-Sitara-Guest']=g;return h}function cmd(p){fetch('/api/command',{method:'POST',headers:hdrs(),body:JSON.stringify(p)}).then(function(r){if(r.ok)load()})}function load(){fetch('/api/state',{headers:{'X-Sitara-Pin':pin}}).then(function(r){if(r.status===401){$('pinErr').textContent='Invalid PIN';return null}if(r.ok)return r.json()}).then(function(d){if(!d)return;sessionStorage.setItem('sitara_pin',pin);$('pinErr').textContent='';$('pinGate').classList.add('hidden');$('remote').classList.remove('hidden');$('jamBadge').classList.remove('hidden');render(d.title,d.artist,d.album,d.positionMs,d.durationMs,d.isPlaying,d.activeLyricLine,d.artworkUrl,d.upNext);syncJam()})}" +
            "function syncJam(){fetch('/api/jam',{headers:hdrs()}).then(function(r){if(r.ok)return r.json()}).then(function(j){if(!j)return;jam={pos:j.positionMs||0,dur:j.durationMs||0,playing:!!j.isPlaying,at:Date.now()};$('jamStatus').textContent='Jam v'+j.jamProtocol+' · '+(j.guestsCount||1)+' synced';render(j.trackTitle,j.artist,j.album,j.positionMs,j.durationMs,j.isPlaying,j.activeLyricLine,j.artworkUrl,j.upNext)})}" +
            "function render(title,artist,album,pos,dur,playing,lyric,art,upNext){$('trackTitle').textContent=title||'Nothing playing';$('trackSub').textContent=[artist,album].filter(Boolean).join(' - ');$('playBtn').textContent=playing?'Pause':'Play';if(art){$('artImg').src=art;$('artImg').classList.remove('hidden')}else{$('artImg').classList.add('hidden')}if(lyric){$('lyricBanner').textContent=lyric;$('lyricBanner').classList.remove('hidden')}else{$('lyricBanner').classList.add('hidden')}$('scrubber').max=Math.max(1,dur||0);$('scrubber').value=pos||0;$('posTxt').textContent=fmt(pos||0);$('durTxt').textContent=fmt(dur||0);var ql=$('queueList');ql.textContent='';(upNext||[]).forEach(function(it){var li=document.createElement('li');var left=document.createElement('span');left.textContent=it.title+' - '+it.artist;var right=document.createElement('span');right.className='muted';right.textContent=fmt(it.durationMs||0);li.appendChild(left);li.appendChild(right);li.onclick=function(){cmd({command:'play_queue_index',index:it.index})};ql.appendChild(li)})}" +
            "$('unlockBtn').onclick=function(){pin=$('pinInput').value.trim();load()};$('jamAddBtn').onclick=function(){var q=$('jamQuery').value.trim();if(!q)return;fetch('/api/queue/add',{method:'POST',headers:hdrs(),body:JSON.stringify({query:q,guest:$('jamGuest').value.trim()})}).then(function(r){$('jamMsg').textContent=r.ok?'Added to Jam queue':'Could not add song';if(r.ok){$('jamQuery').value='';syncJam()}})};" +
            "[['playBtn','toggle_play'],['prevBtn','previous'],['nextBtn','next'],['shuffleBtn','toggle_shuffle'],['repeatBtn','cycle_repeat'],['likeBtn','toggle_like']].forEach(function(x){$(x[0]).onclick=function(){cmd({command:x[1]})}});$('scrubber').onchange=function(){cmd({command:'seek',positionMs:Math.round(Number(this.value))})};setInterval(function(){if(pin.length===6&&!$('remote').classList.contains('hidden'))syncJam()},4000);if(pin.length===6)load();</script></body></html>"
    }
}
