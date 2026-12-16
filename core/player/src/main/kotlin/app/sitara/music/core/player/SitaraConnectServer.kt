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
)
data class ConnectServerStatus(val running: Boolean = false, val host: String? = null, val port: Int = -1, val pin: String? = null) { val url get() = if (running && host != null && port > 0) "http://$host:$port" else null }
fun interface ConnectStateProvider { fun currentState(): ConnectState }
fun interface ConnectCommandHandler { fun onCommand(command: ConnectCommand) }
sealed interface ConnectCommand {
    data object TogglePlay : ConnectCommand; data object Next : ConnectCommand; data object Previous : ConnectCommand; data object ToggleShuffle : ConnectCommand
    data object CycleRepeat : ConnectCommand; data object ToggleLike : ConnectCommand; data class Seek(val positionMs: Long) : ConnectCommand; data class PlayQueueIndex(val index: Int) : ConnectCommand
}

class SitaraConnectServer(
    private val stateProvider: ConnectStateProvider, private val commandHandler: ConnectCommandHandler,
    private val bindAddress: InetAddress = InetAddress.getLoopbackAddress(), private val port: Int = DEFAULT_PORT, pin: String? = null,
) : AutoCloseable {
    val pin: String = pin?.also { require(it.length == PIN_LENGTH && it.all { c -> c in '0'..'9' }) { "PIN must be $PIN_LENGTH digits" } } ?: generatePin()
    private val pinBytes = this.pin.toByteArray(); private val lock = Any(); private val running = AtomicBoolean(false)
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>(); @Volatile private var serverSocket: ServerSocket? = null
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
        runCatching { sock?.close() }; activeSockets.forEach { runCatching { it.close() } }; activeSockets.clear(); pool?.shutdownNow(); runCatching { thread?.join(2_000L) }; runCatching { pool?.awaitTermination(2_000L, TimeUnit.MILLISECONDS) }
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
                    route(p, out)
                    runCatching { socket.shutdownOutput() }
                }
            }
        } catch (_: IOException) {
        } finally {
            activeSockets -= socket
            runCatching { socket.close() }
        }
    }

    private fun route(r: Parse.Req, out: OutputStream) = when (r.path) {
        "/" -> if (r.method != "GET") err405(out, "GET") else writeResp(out, 200, "OK", "text/html; charset=utf-8", REMOTE_HTML, "Content-Security-Policy" to REMOTE_CSP)
        "/api/health" -> if (r.method != "GET") err405(out, "GET") else writeJson(out, 200, "OK", """{"app":"sitara","protocol":1}""")
        "/api/state" -> when { r.method != "GET" -> err405(out, "GET"); !authed(r.h) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}"""); else -> runCatching { stateJson(stateProvider.currentState()) }.fold({ writeJson(out, 200, "OK", it) }, { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") }) }
        "/api/command" -> when {
            r.method != "POST" -> err405(out, "POST"); !authed(r.h) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}""")
            else -> cmdOf(r.body)?.let { c -> runCatching { commandHandler.onCommand(c) }.fold({ writeJson(out, 200, "OK", """{"ok":true}""") }, { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") }) } ?: writeJson(out, 400, "Bad Request", """{"error":"invalid_command"}""")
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
        private const val REMOTE_CSP = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src https: http: data:;"
        private val SECURE_RANDOM = SecureRandom()
        fun generatePin() = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000))
        fun localIpv4Address() = runCatching { NetworkInterface.getNetworkInterfaces()?.asSequence()?.filter { it.isUp && !it.isLoopback }?.flatMap { it.inetAddresses.asSequence() }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }?.hostAddress }.getOrNull()
        private const val REMOTE_HTML = "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Sitara Connect</title><style>body{background:#0b0b0f;color:#f5f2ec;font-family:system-ui;padding:16px;max-width:720px;margin:auto}.card{background:#14141c;border:1px solid #272736;border-radius:18px;padding:18px;margin:12px 0}.hidden{display:none!important}button{background:#1c1c27;color:#f5f2ec;border:1px solid #272736;border-radius:12px;padding:10px 14px;cursor:pointer}.pri{background:#f59e0b;color:#110d04;border:none;font-weight:700}input[type=range]{width:100%;accent-color:#f59e0b}</style></head><body><h2>Sitara Connect</h2><div id=pinGate class=card><input id=pinInput type=password maxlength=6 placeholder=PIN><button id=unlockBtn class=pri>Unlock</button><div id=pinErr></div></div><div id=remote class='card hidden'><h3 id=trackTitle>Nothing playing</h3><p id=trackSub></p><div id=lyricBanner class=hidden></div><input id=scrubber type=range min=0 max=1000 value=0><div><button id=shuffleBtn>Shuf</button><button id=prevBtn>Prev</button><button id=playBtn class=pri>Play</button><button id=nextBtn>Next</button><button id=repeatBtn>Rep</button><button id=likeBtn>Like</button></div><ul id=queueList></ul></div><script>var $=function(i){return document.getElementById(i)},pin=sessionStorage.getItem('sitara_pin')||'';function cmd(p){fetch('/api/command',{method:'POST',headers:{'Content-Type':'application/json','X-Sitara-Pin':pin},body:JSON.stringify(p)}).then(function(r){if(r.ok)load()})};function load(){fetch('/api/state',{headers:{'X-Sitara-Pin':pin}}).then(function(r){if(r.ok)return r.json()}).then(function(d){if(!d)return;sessionStorage.setItem('sitara_pin',pin);$('pinGate').classList.add('hidden');$('remote').classList.remove('hidden');$('trackTitle').textContent=d.title||'Nothing playing';$('trackSub').textContent=[d.artist,d.album].filter(Boolean).join(' - ');$('scrubber').max=Math.max(1,d.durationMs||0);$('scrubber').value=d.positionMs||0;var ql=$('queueList');ql.textContent='';(d.upNext||[]).forEach(function(it){var li=document.createElement('li');li.textContent=it.title+' - '+it.artist;li.onclick=function(){cmd({command:'play_queue_index',index:it.index})};ql.appendChild(li)})})};$('unlockBtn').onclick=function(){pin=$('pinInput').value.trim();load()};[['playBtn','toggle_play'],['prevBtn','previous'],['nextBtn','next'],['shuffleBtn','toggle_shuffle'],['repeatBtn','cycle_repeat'],['likeBtn','toggle_like']].forEach(function(x){$(x[0]).onclick=function(){cmd({command:x[1]})}});$('scrubber').onchange=function(){cmd({command:'seek',positionMs:Math.round(Number(this.value))})};if(pin.length===6)load();</script></body></html>"
    }
}
