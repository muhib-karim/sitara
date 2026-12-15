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
    val trackTitle: String? = null, val artist: String? = null, val album: String? = null,
    val positionMs: Long = 0L, val durationMs: Long = 0L, val isPlaying: Boolean = false,
    val shuffled: Boolean = false, val repeatMode: String = "OFF", val liked: Boolean = false,
    val upNext: List<ConnectQueueItem> = emptyList(), val activeLyricLine: String? = null, val artworkUrl: String? = null,
)

data class ConnectServerStatus(val running: Boolean = false, val host: String? = null, val port: Int = -1, val pin: String? = null) {
    val url: String? get() = if (running && host != null && port > 0) "http://$host:$port" else null
}

fun interface ConnectStateProvider {
    fun currentState(): ConnectState
}

sealed interface ConnectCommand {
    data object TogglePlay : ConnectCommand
    data object Next : ConnectCommand
    data object Previous : ConnectCommand
    data object ToggleShuffle : ConnectCommand
    data object CycleRepeat : ConnectCommand
    data object ToggleLike : ConnectCommand
    data class Seek(val positionMs: Long) : ConnectCommand
    data class PlayQueueIndex(val index: Int) : ConnectCommand
}

fun interface ConnectCommandHandler {
    fun onCommand(command: ConnectCommand)
}

class SitaraConnectServer(
    private val stateProvider: ConnectStateProvider,
    private val commandHandler: ConnectCommandHandler,
    private val bindAddress: InetAddress = InetAddress.getLoopbackAddress(),
    private val port: Int = DEFAULT_PORT,
    pin: String? = null,
) : AutoCloseable {
    val pin: String = pin?.also {
        require(it.length == PIN_LENGTH && it.all { c -> c in '0'..'9' }) { "Sitara Connect PIN must be exactly $PIN_LENGTH ASCII digits" }
    } ?: generatePin()

    private val pinBytes = this.pin.toByteArray()
    private val lifecycleLock = Any()
    private val running = AtomicBoolean(false)
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()
    @Volatile private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workers: ExecutorService? = null
    private val _status = MutableStateFlow(ConnectServerStatus())
    val status: StateFlow<ConnectServerStatus> = _status.asStateFlow()
    val boundPort: Int get() = serverSocket?.takeIf { !it.isClosed }?.localPort ?: -1
    val isRunning: Boolean get() = running.get()

    fun start() = synchronized(lifecycleLock) {
        if (running.get()) return
        val socket = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(bindAddress, port), 16) }
        val workerIds = AtomicInteger(1)
        val pool = ThreadPoolExecutor(2, 8, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(32)) {
            Thread(it, "sitara-connect-worker-${workerIds.getAndIncrement()}").apply { isDaemon = true }
        }
        serverSocket = socket; workers = pool; running.set(true)
        val host = if (bindAddress.isAnyLocalAddress) localIpv4Address() ?: bindAddress.hostAddress else bindAddress.hostAddress
        _status.value = ConnectServerStatus(running = true, host = host, port = socket.localPort, pin = pin)
        acceptThread = Thread({ acceptLoop(socket, pool) }, "sitara-connect-accept").apply { isDaemon = true; start() }
    }

    fun stop() {
        val (sock, thread, pool) = synchronized(lifecycleLock) {
            if (!running.getAndSet(false) && serverSocket == null) return
            Triple(serverSocket, acceptThread, workers).also { serverSocket = null; acceptThread = null; workers = null; _status.value = ConnectServerStatus() }
        }
        runCatching { sock?.close() }
        activeSockets.forEach { runCatching { it.close() } }
        activeSockets.clear()
        pool?.shutdownNow()
        runCatching { thread?.join(2_000L) }
        runCatching { pool?.awaitTermination(2_000L, TimeUnit.MILLISECONDS) }
    }

    override fun close() = stop()

    private fun acceptLoop(server: ServerSocket, pool: ExecutorService) {
        while (running.get() && !server.isClosed) {
            val client = try { server.accept() } catch (_: SocketException) { break } catch (_: IOException) { if (!running.get()) break else continue }
            if (!running.get()) { runCatching { client.close() }; break }
            activeSockets.add(client)
            try {
                pool.execute { handleClient(client) }
            } catch (_: RejectedExecutionException) {
                activeSockets.remove(client)
                runCatching { writeJson(client.getOutputStream(), 503, "Service Unavailable", """{"error":"server_busy"}""") }
                runCatching { client.close() }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 5_000
            val input = socket.getInputStream(); val output = socket.getOutputStream()
            when (val parsed = parseHttpRequest(input) ?: return) {
                is ParseOutcome.Error -> {
                    writeJson(output, parsed.status, parsed.reason, """{"error":"${escapeJson(parsed.code)}"}""")
                    runCatching { socket.shutdownOutput() }
                    drainQuietly(input)
                }
                is ParseOutcome.Request -> { routeRequest(parsed, output); runCatching { socket.shutdownOutput() } }
            }
        } catch (_: IOException) {
        } finally {
            activeSockets.remove(socket); runCatching { socket.close() }
        }
    }

    private fun routeRequest(req: ParseOutcome.Request, out: OutputStream) = when (req.path) {
        "/" -> if (req.method != "GET") methodNotAllowed(out, "GET") else writeResponse(out, 200, "OK", "text/html; charset=utf-8", REMOTE_HTML, listOf("Content-Security-Policy" to REMOTE_CSP))
        "/api/health" -> if (req.method != "GET") methodNotAllowed(out, "GET") else writeJson(out, 200, "OK", """{"app":"sitara","protocol":1}""")
        "/api/state" -> when {
            req.method != "GET" -> methodNotAllowed(out, "GET")
            !isAuthorized(req.headers) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}""")
            else -> runCatching { encodeStateJson(stateProvider.currentState()) }.fold(
                onSuccess = { writeJson(out, 200, "OK", it) },
                onFailure = { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") },
            )
        }
        "/api/command" -> when {
            req.method != "POST" -> methodNotAllowed(out, "POST")
            !isAuthorized(req.headers) -> writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}""")
            else -> parseCommandPayload(req.body)?.let { cmd ->
                runCatching { commandHandler.onCommand(cmd) }.fold(
                    onSuccess = { writeJson(out, 200, "OK", """{"ok":true}""") },
                    onFailure = { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") },
                )
            } ?: writeJson(out, 400, "Bad Request", """{"error":"invalid_command"}""")
        }
        else -> writeJson(out, 404, "Not Found", """{"error":"not_found"}""")
    }

    private fun isAuthorized(headers: Map<String, String>) = headers["x-sitara-pin"]?.let { MessageDigest.isEqual(pinBytes, it.toByteArray()) } == true

    private fun methodNotAllowed(out: OutputStream, allowed: String) = writeJson(out, 405, "Method Not Allowed", """{"error":"method_not_allowed"}""", listOf("Allow" to allowed))

    private fun writeJson(out: OutputStream, status: Int, reason: String, body: String, extra: List<Pair<String, String>> = emptyList()) =
        writeResponse(out, status, reason, "application/json; charset=utf-8", body, extra)

    private fun writeResponse(out: OutputStream, status: Int, reason: String, contentType: String, body: String, extra: List<Pair<String, String>> = emptyList()) {
        val bytes = body.toByteArray()
        val head = buildString(256) {
            append("HTTP/1.1 $status $reason\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\n")
            append("Connection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\n")
            extra.forEach { (k, v) -> append("$k: $v\r\n") }
            append("\r\n")
        }.toByteArray(Charsets.US_ASCII)
        out.write(head); out.write(bytes); out.flush()
    }

    private sealed interface ParseOutcome {
        class Request(val method: String, val path: String, val headers: Map<String, String>, val body: ByteArray) : ParseOutcome
        class Error(val status: Int, val reason: String, val code: String) : ParseOutcome
    }

    private fun badRequest(code: String) = ParseOutcome.Error(400, "Bad Request", code)

    private fun parseHttpRequest(input: InputStream): ParseOutcome? {
        val headerBlock = readHeaderBytes(input) ?: return null
        if (headerBlock.size > MAX_HEADER_BYTES) return ParseOutcome.Error(431, "Request Header Fields Too Large", "headers_too_large")
        val lines = headerBlock.toString(Charsets.ISO_8859_1).split("\r\n")
        val parts = lines.firstOrNull()?.takeIf { it.isNotEmpty() }?.split(' ') ?: return badRequest("malformed_request_line")
        if (parts.size != 3) return badRequest("malformed_request_line")
        val (method, rawTarget, version) = parts
        if (method.isEmpty() || !method.all { it in 'A'..'Z' }) return badRequest("invalid_method")
        if (!rawTarget.startsWith("/") || rawTarget.any { it.code < 0x20 || it.code == 0x7F }) return badRequest("invalid_target")
        if (version != "HTTP/1.1" && version != "HTTP/1.0") return badRequest("unsupported_http_version")
        val headers = HashMap<String, String>()
        var clSeen = false; var cl = 0
        for (i in 1 until lines.size) {
            val line = lines[i].ifEmpty { continue }
            val colon = line.indexOf(':').takeIf { it > 0 } ?: return badRequest("malformed_header")
            val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
            if (name.isEmpty() || name.any { it.code <= 0x20 }) return badRequest("malformed_header_name")
            val value = line.substring(colon + 1).trim()
            if (name == "transfer-encoding") return badRequest("unsupported_transfer_encoding")
            if (name == "content-length") {
                if (clSeen) return badRequest("duplicate_content_length")
                clSeen = true
                cl = value.toIntOrNull()?.takeIf { it >= 0 } ?: return badRequest("invalid_content_length")
                if (cl > MAX_BODY_BYTES) return ParseOutcome.Error(413, "Payload Too Large", "payload_too_large")
            } else {
                headers[name] = value
            }
        }
        val body = if (cl > 0) try { readExactBytes(input, cl) } catch (_: EOFException) { return badRequest("truncated_body") } else EMPTY_BYTES
        return ParseOutcome.Request(method, rawTarget.substringBefore('?'), headers, body)
    }

    private fun readHeaderBytes(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(512); var state = 0
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toByteArray()
            out.write(b)
            if (out.size() > MAX_HEADER_BYTES) return out.toByteArray()
            state = when {
                state == 0 && b == '\r'.code -> 1
                state == 1 && b == '\n'.code -> 2
                state == 2 && b == '\r'.code -> 3
                state == 3 && b == '\n'.code -> return out.toByteArray().copyOf(out.size() - 4)
                b == '\r'.code -> 1
                else -> 0
            }
        }
    }

    private fun readExactBytes(input: InputStream, length: Int): ByteArray = ByteArray(length).also { buf ->
        var off = 0
        while (off < length) {
            val r = input.read(buf, off, length - off)
            if (r < 0) throw EOFException("Unexpected end of HTTP body")
            off += r
        }
    }

    private fun drainQuietly(input: InputStream) = runCatching {
        val sink = ByteArray(1024); var rem = 65_536
        while (rem > 0 && input.available() > 0) { val r = input.read(sink, 0, minOf(sink.size, rem)); if (r <= 0) break; rem -= r }
    }

    private fun encodeStateJson(s: ConnectState): String = buildString(512) {
        fun field(k: String, v: String?) { append("\"$k\":"); if (v == null) append("null") else append('"').append(escapeJson(v)).append('"') }
        append('{'); field("title", s.trackTitle); append(','); field("artist", s.artist); append(','); field("album", s.album)
        append(",\"positionMs\":${s.positionMs.coerceAtLeast(0L)},\"durationMs\":${s.durationMs.coerceAtLeast(0L)},\"isPlaying\":${s.isPlaying},\"shuffled\":${s.shuffled},")
        field("repeatMode", s.repeatMode); append(",\"liked\":${s.liked},\"upNext\":[")
        s.upNext.forEachIndexed { idx, it ->
            if (idx > 0) append(',')
            append("{\"index\":${it.index},"); field("title", it.title); append(','); field("artist", it.artist); append(",\"durationMs\":${it.durationMs.coerceAtLeast(0L)}}")
        }
        append("],"); field("activeLyricLine", s.activeLyricLine); append(','); field("artworkUrl", s.artworkUrl); append('}')
    }

    private fun escapeJson(value: String): String = buildString(value.length + 8) {
        for (c in value) {
            when (c) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (c.code < 0x20) append(String.format(Locale.ROOT, "\\u%04x", c.code)) else append(c)
            }
        }
    }

    private fun parseCommandPayload(body: ByteArray): ConnectCommand? {
        val obj = body.takeIf { it.isNotEmpty() }?.let { parseFlatJsonObject(it.toString(Charsets.UTF_8)) } ?: return null
        return when (obj["command"] as? String) {
            "toggle_play" -> ConnectCommand.TogglePlay
            "next" -> ConnectCommand.Next
            "previous" -> ConnectCommand.Previous
            "toggle_shuffle" -> ConnectCommand.ToggleShuffle
            "cycle_repeat" -> ConnectCommand.CycleRepeat
            "toggle_like" -> ConnectCommand.ToggleLike
            "seek" -> (obj["positionMs"] as? Long)?.takeIf { it >= 0L }?.let(ConnectCommand::Seek)
            "play_queue_index" -> (obj["index"] as? Long)?.takeIf { it in 0L..Int.MAX_VALUE }?.let { ConnectCommand.PlayQueueIndex(it.toInt()) }
            else -> null
        }
    }

    private fun parseFlatJsonObject(src: String): Map<String, Any?>? {
        fun ws(s: Int): Int { var k = s; while (k < src.length && src[k] in " \t\r\n") k++; return k }
        var i = ws(0)
        if (i >= src.length || src[i] != '{') return null
        i = ws(i + 1)
        val result = LinkedHashMap<String, Any?>()
        if (i < src.length && src[i] == '}') return if (ws(i + 1) == src.length) result else null
        while (true) {
            val (key, afterKey) = parseJsonString(src, i) ?: return null
            i = ws(afterKey)
            if (i >= src.length || src[i] != ':') return null
            val (value, afterVal) = parseJsonScalar(src, ws(i + 1)) ?: return null
            result[key] = value; i = ws(afterVal)
            if (i >= src.length) return null
            when (src[i]) {
                ',' -> i = ws(i + 1)
                '}' -> return if (ws(i + 1) == src.length) result else null
                else -> return null
            }
        }
    }

    private fun parseJsonString(src: String, start: Int): Pair<String, Int>? {
        if (start >= src.length || src[start] != '"') return null
        val sb = StringBuilder(); var i = start + 1
        while (i < src.length) {
            val c = src[i]
            when {
                c == '"' -> return sb.toString() to (i + 1)
                c.code < 0x20 -> return null
                c == '\\' -> {
                    if (++i >= src.length) return null
                    when (val esc = src[i]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 >= src.length) return null
                            sb.append((src.substring(i + 1, i + 5).toIntOrNull(16) ?: return null).toChar()); i += 4
                        }
                        else -> return null
                    }
                    i++
                }
                else -> { sb.append(c); i++ }
            }
        }
        return null
    }

    private fun parseJsonScalar(src: String, start: Int): Pair<Any?, Int>? {
        if (start >= src.length) return null
        return when (src[start]) {
            '"' -> parseJsonString(src, start)
            't' -> if (src.startsWith("true", start)) true to (start + 4) else null
            'f' -> if (src.startsWith("false", start)) false to (start + 5) else null
            'n' -> if (src.startsWith("null", start)) null to (start + 4) else null
            '-', in '0'..'9' -> {
                var i = if (src[start] == '-') start + 1 else start
                val d0 = i
                while (i < src.length && src[i] in '0'..'9') i++
                if (i == d0 || (i - d0 > 1 && src[d0] == '0') || (i < src.length && src[i] in ".eE")) return null
                (src.substring(start, i).toLongOrNull() ?: return null) to i
            }
            else -> null
        }
    }

    companion object {
        const val DEFAULT_PORT = 8742
        const val PIN_LENGTH = 6
        const val MAX_BODY_BYTES = 4096
        const val PIN_HEADER = "X-Sitara-Pin"
        private const val MAX_HEADER_BYTES = 8192
        private const val REMOTE_CSP = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src https: http: data:;"
        private val EMPTY_BYTES = ByteArray(0)
        private val SECURE_RANDOM = SecureRandom()

        fun generatePin(): String = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000))

        fun localIpv4Address(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces()?.asSequence()?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { it.inetAddresses.asSequence() }
                ?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }?.hostAddress
        }.getOrNull()

        private val REMOTE_HTML = "<!doctype html><html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1,viewport-fit=cover\"><title>Sitara Connect</title><style>" +
            ":root{--bg:#0b0b0f;--sf:#14141c;--sf2:#1c1c27;--bd:#272736;--ink:#f5f2ec;--mu:#9a96a6;--sa:#f59e0b;--sas:rgba(245,158,11,.16);--dg:#f87171}*{box-sizing:border-box;margin:0;padding:0}" +
            "body{background:radial-gradient(1200px 600px at 50% -10%,rgba(245,158,11,.14),transparent 60%),var(--bg);color:var(--ink);font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;min-height:100vh;display:flex;justify-content:center;padding:16px}" +
            ".shell{width:100%;max-width:920px;display:flex;flex-direction:column;gap:16px}.top{display:flex;align-items:center;justify-content:space-between;padding:4px 2px}.brand{display:flex;align-items:center;gap:10px;font-weight:700;letter-spacing:.02em;font-size:1.05rem}.dot{width:10px;height:10px;border-radius:50%;background:var(--sa);box-shadow:0 0 12px var(--sa)}" +
            ".pill{background:var(--sf);border:1px solid var(--bd);color:var(--mu);border-radius:999px;padding:6px 12px;font-size:.8rem;cursor:pointer}.pill:hover{border-color:var(--sa);color:var(--ink)}.card{background:var(--sf);border:1px solid var(--bd);border-radius:20px;padding:20px}" +
            ".pin-box{max-width:380px;margin:48px auto;text-align:center;display:flex;flex-direction:column;gap:14px}.pin-box h1{font-size:1.35rem}.pin-box p{color:var(--mu);font-size:.92rem;line-height:1.45}.pin-input{background:var(--sf2);border:1px solid var(--bd);color:var(--ink);border-radius:14px;padding:14px;font-size:1.6rem;letter-spacing:.35em;text-align:center;width:100%;outline:none}" +
            ".pin-input:focus{border-color:var(--sa);box-shadow:0 0 0 3px var(--sas)}.primary{background:var(--sa);color:#110d04;border:none;border-radius:14px;padding:13px 18px;font-weight:700;font-size:.98rem;cursor:pointer}.primary:active{transform:scale(.98)}.err{color:var(--dg);font-size:.86rem;min-height:1.2em}.grid{display:grid;grid-template-columns:1fr;gap:16px}@media(min-width:740px){.grid{grid-template-columns:1.1fr .9fr;align-items:start}}" +
            ".cover-wrap{aspect-ratio:1/1;max-width:300px;width:100%;margin:0 auto 16px;border-radius:18px;overflow:hidden;border:1px solid var(--bd);background:radial-gradient(circle at 30% 25%,rgba(245,158,11,.35),#18151f 70%);display:flex;align-items:center;justify-content:center}.cover-wrap img{width:100%;height:100%;object-fit:cover;display:none}.emblem{font-size:3rem;color:var(--sa);opacity:.85;user-select:none}" +
            ".meta{text-align:center;margin-bottom:14px}.title{font-size:1.25rem;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.sub{color:var(--mu);font-size:.92rem;margin-top:4px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.lyric-banner{background:var(--sas);border:1px solid rgba(245,158,11,.3);color:#fde68a;border-radius:12px;padding:10px 14px;text-align:center;font-size:.9rem;margin-bottom:14px;min-height:40px;display:flex;align-items:center;justify-content:center}" +
            ".scrub{display:flex;flex-direction:column;gap:6px;margin-bottom:16px}input[type=range]{width:100%;accent-color:var(--sa);cursor:pointer}.times{display:flex;justify-content:space-between;color:var(--mu);font-size:.78rem;font-variant-numeric:tabular-nums}.controls{display:flex;align-items:center;justify-content:space-between;gap:8px}" +
            ".btn{background:var(--sf2);border:1px solid var(--bd);color:var(--ink);border-radius:14px;min-width:44px;height:44px;padding:0 12px;font-size:.95rem;cursor:pointer;display:inline-flex;align-items:center;justify-content:center}.btn:hover{border-color:var(--sa)}.btn.active,.tab.active{background:var(--sas);border-color:var(--sa);color:var(--sa)}.play-btn{width:60px;height:60px;border-radius:50%;background:var(--sa);color:#110d04;border:none;font-size:1.35rem;font-weight:700;cursor:pointer;box-shadow:0 6px 24px rgba(245,158,11,.32)}" +
            ".tabs{display:flex;gap:8px;margin-bottom:12px}.tab{flex:1;background:var(--sf2);border:1px solid var(--bd);color:var(--mu);border-radius:12px;padding:9px;font-weight:600;cursor:pointer}.queue{list-style:none;display:flex;flex-direction:column;gap:8px;max-height:420px;overflow:auto}.q-item{background:var(--sf2);border:1px solid var(--bd);border-radius:12px;padding:10px 12px;cursor:pointer;display:flex;justify-content:space-between;align-items:center;gap:10px}.q-item:hover{border-color:var(--sa)}" +
            ".q-title{font-size:.92rem;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.q-artist{font-size:.8rem;color:var(--mu);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.q-dur{font-size:.78rem;color:var(--mu);font-variant-numeric:tabular-nums}.lyrics-panel{min-height:220px;display:flex;align-items:center;justify-content:center;text-align:center;font-size:1.15rem;line-height:1.6;color:#fde68a;padding:16px}.hidden{display:none!important}</style></head><body>" +
            "<div class=\"shell\"><header class=\"top\"><div class=\"brand\"><span class=\"dot\"></span><span>Sitara Connect</span></div><button id=\"lockBtn\" class=\"pill hidden\" type=\"button\">Lock</button></header>" +
            "<section id=\"pinGate\" class=\"card pin-box\"><h1>Connect to Sitara</h1><p>Enter the 6-digit PIN shown in Sitara on your device to control playback over Wi-Fi.</p><input id=\"pinInput\" class=\"pin-input\" type=\"password\" inputmode=\"numeric\" maxlength=\"6\" autocomplete=\"off\" placeholder=\"••••••\"><button id=\"unlockBtn\" class=\"primary\" type=\"button\">Unlock Remote</button><div id=\"pinErr\" class=\"err\"></div></section>" +
            "<main id=\"remote\" class=\"grid hidden\"><section class=\"card\"><div class=\"cover-wrap\"><img id=\"coverImg\" alt=\"Cover art\"><span id=\"coverEmblem\" class=\"emblem\">&#9733;</span></div><div class=\"meta\"><div id=\"trackTitle\" class=\"title\">Nothing playing</div><div id=\"trackSub\" class=\"sub\">Pick a song in Sitara</div></div><div id=\"lyricBanner\" class=\"lyric-banner hidden\"></div><div class=\"scrub\"><input id=\"scrubber\" type=\"range\" min=\"0\" max=\"1000\" value=\"0\"><div class=\"times\"><span id=\"posTxt\">0:00</span><span id=\"durTxt\">0:00</span></div></div>" +
            "<div class=\"controls\"><button id=\"shuffleBtn\" class=\"btn\" type=\"button\" title=\"Shuffle\">Shuf</button><button id=\"prevBtn\" class=\"btn\" type=\"button\" title=\"Previous\">&#9198;</button><button id=\"playBtn\" class=\"play-btn\" type=\"button\" title=\"Play / Pause\">&#9654;</button><button id=\"nextBtn\" class=\"btn\" type=\"button\" title=\"Next\">&#9197;</button><button id=\"repeatBtn\" class=\"btn\" type=\"button\" title=\"Repeat\">Rep</button><button id=\"likeBtn\" class=\"btn\" type=\"button\" title=\"Like\">&#9825;</button></div></section>" +
            "<section class=\"card\"><div class=\"tabs\"><button id=\"tabQueue\" class=\"tab active\" type=\"button\">Up Next</button><button id=\"tabLyrics\" class=\"tab\" type=\"button\">Lyrics</button></div><ul id=\"queueList\" class=\"queue\"></ul><div id=\"lyricsPanel\" class=\"lyrics-panel hidden\">No active lyrics</div></section></main></div><script>(function(){" +
            "var $=function(id){return document.getElementById(id)},pin=sessionStorage.getItem('sitara_pin')||'',pt=null,drag=false,dur=0,fmt=function(ms){var t=Math.max(0,Math.floor((ms||0)/1000)),s=t%60;return Math.floor(t/60)+':'+(s<10?'0':'')+s};" +
            "function gate(m){if(pt){clearInterval(pt);pt=null}pin='';sessionStorage.removeItem('sitara_pin');$('pinGate').classList.remove('hidden');$('remote').classList.add('hidden');$('lockBtn').classList.add('hidden');$('pinErr').textContent=m||''}" +
            "function show(){$('pinGate').classList.add('hidden');$('remote').classList.remove('hidden');$('lockBtn').classList.remove('hidden');if(!pt)pt=setInterval(function(){if(!document.hidden)load()},1000)}" +
            "function render(st){$('trackTitle').textContent=st.title||'Nothing playing';$('trackSub').textContent=[st.artist,st.album].filter(Boolean).join(' \\u00B7 ')||'Sitara';var img=$('coverImg'),em=$('coverEmblem');if(st.artworkUrl){if(img.src!==st.artworkUrl)img.src=st.artworkUrl;img.style.display='block';em.style.display='none'}else{img.style.display='none';em.style.display='block'}dur=st.durationMs||0;var sc=$('scrubber');sc.max=String(Math.max(1,dur));if(!drag){sc.value=String(Math.min(dur,st.positionMs||0));$('posTxt').textContent=fmt(st.positionMs)}$('durTxt').textContent=fmt(dur);$('playBtn').innerHTML=st.isPlaying?'&#10074;&#10074;':'&#9654;';$('shuffleBtn').classList.toggle('active',!!st.shuffled);var rb=$('repeatBtn');rb.classList.toggle('active',st.repeatMode&&st.repeatMode!=='OFF');rb.textContent=st.repeatMode==='ONE'?'Rep 1':st.repeatMode==='ALL'?'Rep All':'Rep';var lb=$('likeBtn');lb.classList.toggle('active',!!st.liked);lb.innerHTML=st.liked?'&#9829;':'&#9825;';var ly=$('lyricBanner'),lp=$('lyricsPanel');if(st.activeLyricLine){ly.textContent=st.activeLyricLine;ly.classList.remove('hidden');lp.textContent=st.activeLyricLine}else{ly.classList.add('hidden');lp.textContent='No synced lyrics active'}var ql=$('queueList');ql.textContent='';var ls=st.upNext||[];if(!ls.length){var e=document.createElement('li');e.className='q-artist';e.textContent='Queue is empty';ql.appendChild(e)}else ls.forEach(function(it){var li=document.createElement('li');li.className='q-item';var lf=document.createElement('div');lf.style.minWidth='0';var t=document.createElement('div');t.className='q-title';t.textContent=it.title||'';var a=document.createElement('div');a.className='q-artist';a.textContent=it.artist||'';lf.appendChild(t);lf.appendChild(a);var d=document.createElement('span');d.className='q-dur';d.textContent=fmt(it.durationMs);li.appendChild(lf);li.appendChild(d);li.onclick=function(){cmd({command:'play_queue_index',index:it.index})};ql.appendChild(li)})}" +
            "function load(u){return fetch('/api/state',{headers:{'X-Sitara-Pin':pin}}).then(function(r){if(r.status===401){gate(u?'Incorrect PIN. Check Sitara and try again.':'Session locked. Re-enter PIN.');return}if(!r.ok)return;return r.json().then(function(d){sessionStorage.setItem('sitara_pin',pin);show();render(d)})}).catch(function(){if(u)$('pinErr').textContent='Could not reach Sitara on this network.'})}" +
            "function cmd(p){fetch('/api/command',{method:'POST',headers:{'Content-Type':'application/json','X-Sitara-Pin':pin},body:JSON.stringify(p)}).then(function(r){if(r.status===401)gate('Session expired.');else if(r.ok)load(false)}).catch(function(){})}" +
            "function unlock(){var v=($('pinInput').value||'').trim();if(v.length!==6){$('pinErr').textContent='Enter all 6 digits.';return}$('pinErr').textContent='';pin=v;load(true)}$('unlockBtn').onclick=unlock;$('pinInput').onkeydown=function(e){if(e.key==='Enter')unlock()};$('lockBtn').onclick=function(){gate('')};[['playBtn','toggle_play'],['prevBtn','previous'],['nextBtn','next'],['shuffleBtn','toggle_shuffle'],['repeatBtn','cycle_repeat'],['likeBtn','toggle_like']].forEach(function(x){$(x[0]).onclick=function(){cmd({command:x[1]})}});var sc=$('scrubber');sc.oninput=function(){drag=true;$('posTxt').textContent=fmt(Number(sc.value))};sc.onchange=function(){drag=false;cmd({command:'seek',positionMs:Math.round(Number(sc.value))})};function tab(q){$('tabQueue').classList.toggle('active',q);$('tabLyrics').classList.toggle('active',!q);$('queueList').classList.toggle('hidden',!q);$('lyricsPanel').classList.toggle('hidden',q)}$('tabQueue').onclick=function(){tab(true)};$('tabLyrics').onclick=function(){tab(false)};if(pin.length===6)load(false);})();</script></body></html>"
    }
}
