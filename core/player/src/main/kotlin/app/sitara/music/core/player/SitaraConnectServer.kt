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
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A single upcoming track shown in Sitara Connect's remote queue list. */
data class ConnectQueueItem(
    val index: Int,
    val title: String,
    val artist: String,
    val durationMs: Long = 0L,
)

/** Snapshot of playback state exposed to authenticated Sitara Connect clients. */
data class ConnectState(
    val trackTitle: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val isPlaying: Boolean = false,
    val shuffled: Boolean = false,
    val repeatMode: String = "OFF",
    val liked: Boolean = false,
    val upNext: List<ConnectQueueItem> = emptyList(),
    val activeLyricLine: String? = null,
    val artworkUrl: String? = null,
)

/** Live lifecycle status of [SitaraConnectServer], suitable for UI display and QR generation. */
data class ConnectServerStatus(
    val running: Boolean = false,
    val host: String? = null,
    val port: Int = -1,
    val pin: String? = null,
) {
    val url: String?
        get() = if (running && host != null && port > 0) "http://$host:$port" else null
}

/** Supplies the latest playback state to [SitaraConnectServer]. */
fun interface ConnectStateProvider {
    fun currentState(): ConnectState
}

/** Allowlisted remote-control commands accepted by [SitaraConnectServer]. */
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

/** Receives validated remote-control commands from [SitaraConnectServer]. */
fun interface ConnectCommandHandler {
    fun onCommand(command: ConnectCommand)
}

/**
 * Zero-external-dependency, pure-JVM LAN remote-control HTTP server for Sitara.
 *
 * Serves a self-contained obsidian+saffron responsive web remote at `GET /`, an
 * unauthenticated discovery ping at `GET /api/health`, and PIN-authenticated playback
 * state (`GET /api/state`) and allowlisted command control (`POST /api/command`).
 *
 * Security hardening:
 * - Cryptographically random 6-digit session PIN ([SecureRandom]), verified in constant
 *   time via [MessageDigest.isEqual].
 * - Strict HTTP/1.1 framing with bounded header (8 KB) and body (4 KB) limits.
 * - Rejects chunked transfer smuggling, malformed requests, and non-allowlisted commands.
 * - Never logs the PIN or request headers; releases all sockets and threads cleanly on [stop].
 */
class SitaraConnectServer(
    private val stateProvider: ConnectStateProvider,
    private val commandHandler: ConnectCommandHandler,
    private val bindAddress: InetAddress = InetAddress.getLoopbackAddress(),
    private val port: Int = DEFAULT_PORT,
    pin: String? = null,
) : AutoCloseable {
    val pin: String = pin?.also {
        require(it.length == PIN_LENGTH && it.all { c -> c in '0'..'9' }) {
            "Sitara Connect PIN must be exactly $PIN_LENGTH ASCII digits"
        }
    } ?: generatePin()

    private val pinBytes: ByteArray = this.pin.toByteArray(Charsets.UTF_8)
    private val lifecycleLock = Any()
    private val running = AtomicBoolean(false)
    private val activeSockets = ConcurrentHashMap.newKeySet<Socket>()

    @Volatile
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private var workers: ExecutorService? = null

    private val _status = MutableStateFlow(ConnectServerStatus())
    val status: StateFlow<ConnectServerStatus> = _status.asStateFlow()

    /** The actual TCP port the server is bound to, or `-1` when not running. */
    val boundPort: Int
        get() = serverSocket?.takeIf { !it.isClosed }?.localPort ?: -1

    val isRunning: Boolean
        get() = running.get()

    /** Starts listening on [bindAddress]:[port]. Idempotent if already running. */
    fun start() {
        synchronized(lifecycleLock) {
            if (running.get()) return
            val socket = ServerSocket()
            socket.reuseAddress = true
            socket.bind(InetSocketAddress(bindAddress, port), BACKLOG)
            val actualPort = socket.localPort

            val workerIds = AtomicInteger(1)
            val pool = ThreadPoolExecutor(
                CORE_WORKERS,
                MAX_WORKERS,
                30L,
                TimeUnit.SECONDS,
                ArrayBlockingQueue(WORKER_QUEUE_CAPACITY),
                ThreadFactory { runnable ->
                    Thread(runnable, "sitara-connect-worker-${workerIds.getAndIncrement()}").apply {
                        isDaemon = true
                    }
                },
            )

            serverSocket = socket
            workers = pool
            running.set(true)

            val displayHost = if (bindAddress.isAnyLocalAddress) {
                localIpv4Address() ?: bindAddress.hostAddress
            } else {
                bindAddress.hostAddress
            }
            _status.value = ConnectServerStatus(
                running = true,
                host = displayHost,
                port = actualPort,
                pin = pin,
            )

            val acceptor = Thread({ acceptLoop(socket, pool) }, "sitara-connect-accept").apply {
                isDaemon = true
                start()
            }
            acceptThread = acceptor
        }
    }

    /** Stops the server and closes the listening socket, active client sockets, and worker pool. */
    fun stop() {
        val socketToClose: ServerSocket?
        val threadToJoin: Thread?
        val poolToStop: ExecutorService?

        synchronized(lifecycleLock) {
            if (!running.getAndSet(false) && serverSocket == null) return
            socketToClose = serverSocket
            threadToJoin = acceptThread
            poolToStop = workers
            serverSocket = null
            acceptThread = null
            workers = null
            _status.value = ConnectServerStatus()
        }

        runCatching { socketToClose?.close() }
        for (client in activeSockets) {
            runCatching { client.close() }
        }
        activeSockets.clear()

        poolToStop?.shutdownNow()
        runCatching { threadToJoin?.join(SHUTDOWN_TIMEOUT_MS) }
        runCatching { poolToStop?.awaitTermination(SHUTDOWN_TIMEOUT_MS, TimeUnit.MILLISECONDS) }
    }

    override fun close() = stop()

    private fun acceptLoop(server: ServerSocket, pool: ExecutorService) {
        while (running.get() && !server.isClosed) {
            val client = try {
                server.accept()
            } catch (_: SocketException) {
                break
            } catch (_: IOException) {
                if (!running.get()) break
                continue
            }

            if (!running.get()) {
                runCatching { client.close() }
                break
            }

            activeSockets.add(client)
            try {
                pool.execute { handleClient(client) }
            } catch (_: RejectedExecutionException) {
                activeSockets.remove(client)
                runCatching {
                    writeResponse(
                        out = client.getOutputStream(),
                        status = 503,
                        reason = "Service Unavailable",
                        contentType = CONTENT_TYPE_JSON,
                        body = """{"error":"server_busy"}""",
                    )
                }
                runCatching { client.close() }
            }
        }
    }

    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = SOCKET_TIMEOUT_MS
            val input = socket.getInputStream()
            val output = socket.getOutputStream()

            val parsed = parseHttpRequest(input) ?: return
            when (parsed) {
                is ParseOutcome.Error -> {
                    writeResponse(
                        out = output,
                        status = parsed.status,
                        reason = parsed.reason,
                        contentType = CONTENT_TYPE_JSON,
                        body = """{"error":"${escapeJson(parsed.code)}"}""",
                    )
                    // Gracefully finish half-close and drain small unread client bytes to avoid TCP RST on 413/431.
                    runCatching { socket.shutdownOutput() }
                    drainQuietly(input)
                }
                is ParseOutcome.Request -> {
                    routeRequest(parsed, output)
                    runCatching { socket.shutdownOutput() }
                }
            }
        } catch (_: IOException) {
            // Connection dropped or timed out; close cleanly without logging sensitive data.
        } finally {
            activeSockets.remove(socket)
            runCatching { socket.close() }
        }
    }

    private fun routeRequest(request: ParseOutcome.Request, output: OutputStream) {
        val path = request.path
        val method = request.method

        when (path) {
            "/" -> {
                if (method != "GET") {
                    writeMethodNotAllowed(output, "GET")
                    return
                }
                writeResponse(
                    out = output,
                    status = 200,
                    reason = "OK",
                    contentType = CONTENT_TYPE_HTML,
                    body = REMOTE_HTML,
                    extraHeaders = listOf("Content-Security-Policy" to REMOTE_CSP),
                )
            }
            "/api/health" -> {
                if (method != "GET") {
                    writeMethodNotAllowed(output, "GET")
                    return
                }
                writeResponse(
                    out = output,
                    status = 200,
                    reason = "OK",
                    contentType = CONTENT_TYPE_JSON,
                    body = """{"app":"sitara","protocol":$PROTOCOL_VERSION}""",
                )
            }
            "/api/state" -> {
                if (method != "GET") {
                    writeMethodNotAllowed(output, "GET")
                    return
                }
                if (!isAuthorized(request.headers)) {
                    writeUnauthorized(output)
                    return
                }
                val stateJson = try {
                    encodeStateJson(stateProvider.currentState())
                } catch (_: Exception) {
                    writeInternalError(output)
                    return
                }
                writeResponse(
                    out = output,
                    status = 200,
                    reason = "OK",
                    contentType = CONTENT_TYPE_JSON,
                    body = stateJson,
                )
            }
            "/api/command" -> {
                if (method != "POST") {
                    writeMethodNotAllowed(output, "POST")
                    return
                }
                if (!isAuthorized(request.headers)) {
                    writeUnauthorized(output)
                    return
                }
                val command = parseCommandPayload(request.body)
                if (command == null) {
                    writeResponse(
                        out = output,
                        status = 400,
                        reason = "Bad Request",
                        contentType = CONTENT_TYPE_JSON,
                        body = """{"error":"invalid_command"}""",
                    )
                    return
                }
                try {
                    commandHandler.onCommand(command)
                } catch (_: Exception) {
                    writeInternalError(output)
                    return
                }
                writeResponse(
                    out = output,
                    status = 200,
                    reason = "OK",
                    contentType = CONTENT_TYPE_JSON,
                    body = """{"ok":true}""",
                )
            }
            else -> {
                writeResponse(
                    out = output,
                    status = 404,
                    reason = "Not Found",
                    contentType = CONTENT_TYPE_JSON,
                    body = """{"error":"not_found"}""",
                )
            }
        }
    }

    private fun isAuthorized(headers: Map<String, String>): Boolean {
        val provided = headers[PIN_HEADER_LOWER] ?: return false
        return MessageDigest.isEqual(pinBytes, provided.toByteArray(Charsets.UTF_8))
    }

    private fun writeUnauthorized(output: OutputStream) {
        writeResponse(
            out = output,
            status = 401,
            reason = "Unauthorized",
            contentType = CONTENT_TYPE_JSON,
            body = """{"error":"unauthorized"}""",
        )
    }

    private fun writeMethodNotAllowed(output: OutputStream, allowed: String) {
        writeResponse(
            out = output,
            status = 405,
            reason = "Method Not Allowed",
            contentType = CONTENT_TYPE_JSON,
            body = """{"error":"method_not_allowed"}""",
            extraHeaders = listOf("Allow" to allowed),
        )
    }

    private fun writeInternalError(output: OutputStream) {
        writeResponse(
            out = output,
            status = 500,
            reason = "Internal Server Error",
            contentType = CONTENT_TYPE_JSON,
            body = """{"error":"internal_error"}""",
        )
    }

    private fun writeResponse(
        out: OutputStream,
        status: Int,
        reason: String,
        contentType: String,
        body: String,
        extraHeaders: List<Pair<String, String>> = emptyList(),
    ) {
        val bodyBytes = body.toByteArray(Charsets.UTF_8)
        val head = StringBuilder(256).apply {
            append("HTTP/1.1 ").append(status).append(' ').append(reason).append("\r\n")
            append("Content-Type: ").append(contentType).append("\r\n")
            append("Content-Length: ").append(bodyBytes.size).append("\r\n")
            append("Connection: close\r\n")
            append("Cache-Control: no-store\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("X-Frame-Options: DENY\r\n")
            append("Referrer-Policy: no-referrer\r\n")
            for ((name, value) in extraHeaders) {
                append(name).append(": ").append(value).append("\r\n")
            }
            append("\r\n")
        }.toString().toByteArray(Charsets.US_ASCII)
        out.write(head)
        out.write(bodyBytes)
        out.flush()
    }

    // --- Strict HTTP/1.1 framing & parsing ---

    private sealed interface ParseOutcome {
        class Request(
            val method: String,
            val path: String,
            val headers: Map<String, String>,
            val body: ByteArray,
        ) : ParseOutcome

        class Error(val status: Int, val reason: String, val code: String) : ParseOutcome
    }

    private fun parseHttpRequest(input: InputStream): ParseOutcome? {
        val headerBlock = readHeaderBytes(input) ?: return null
        if (headerBlock.size > MAX_HEADER_BYTES) {
            return ParseOutcome.Error(431, "Request Header Fields Too Large", "headers_too_large")
        }

        val headerText = headerBlock.toString(Charsets.ISO_8859_1)
        val lines = headerText.split("\r\n")
        if (lines.isEmpty() || lines[0].isEmpty()) {
            return ParseOutcome.Error(400, "Bad Request", "malformed_request_line")
        }

        val requestParts = lines[0].split(' ')
        if (requestParts.size != 3) {
            return ParseOutcome.Error(400, "Bad Request", "malformed_request_line")
        }
        val method = requestParts[0]
        val rawTarget = requestParts[1]
        val version = requestParts[2]

        if (method.isEmpty() || !method.all { it in 'A'..'Z' }) {
            return ParseOutcome.Error(400, "Bad Request", "invalid_method")
        }
        if (!rawTarget.startsWith("/") || rawTarget.any { it.code < 0x20 || it.code == 0x7F }) {
            return ParseOutcome.Error(400, "Bad Request", "invalid_target")
        }
        if (version != "HTTP/1.1" && version != "HTTP/1.0") {
            return ParseOutcome.Error(400, "Bad Request", "unsupported_http_version")
        }

        val headers = HashMap<String, String>()
        var contentLengthSeen = false
        var contentLength = 0

        for (i in 1 until lines.size) {
            val line = lines[i]
            if (line.isEmpty()) continue
            val colon = line.indexOf(':')
            if (colon <= 0) {
                return ParseOutcome.Error(400, "Bad Request", "malformed_header")
            }
            val name = line.substring(0, colon).trim().lowercase(Locale.ROOT)
            if (name.isEmpty() || name.any { it.code <= 0x20 }) {
                return ParseOutcome.Error(400, "Bad Request", "malformed_header_name")
            }
            val value = line.substring(colon + 1).trim()
            if (name == "transfer-encoding") {
                return ParseOutcome.Error(400, "Bad Request", "unsupported_transfer_encoding")
            }
            if (name == "content-length") {
                if (contentLengthSeen) {
                    return ParseOutcome.Error(400, "Bad Request", "duplicate_content_length")
                }
                contentLengthSeen = true
                val parsedLen = value.toIntOrNull()
                if (parsedLen == null || parsedLen < 0) {
                    return ParseOutcome.Error(400, "Bad Request", "invalid_content_length")
                }
                if (parsedLen > MAX_BODY_BYTES) {
                    return ParseOutcome.Error(413, "Payload Too Large", "payload_too_large")
                }
                contentLength = parsedLen
            } else {
                headers[name] = value
            }
        }

        val body = if (contentLength > 0) {
            try {
                readExactBytes(input, contentLength)
            } catch (_: EOFException) {
                return ParseOutcome.Error(400, "Bad Request", "truncated_body")
            }
        } else {
            EMPTY_BYTES
        }

        val path = rawTarget.substringBefore('?')
        return ParseOutcome.Request(method, path, headers, body)
    }

    private fun readHeaderBytes(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream(512)
        var state = 0 // Tracks \r\n\r\n match
        while (true) {
            val b = input.read()
            if (b < 0) {
                return if (out.size() == 0) null else out.toByteArray()
            }
            out.write(b)
            if (out.size() > MAX_HEADER_BYTES) {
                return out.toByteArray()
            }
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

    private fun readExactBytes(input: InputStream, length: Int): ByteArray {
        val buf = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(buf, offset, length - offset)
            if (read < 0) throw EOFException("Unexpected end of HTTP body")
            offset += read
        }
        return buf
    }

    private fun drainQuietly(input: InputStream) {
        runCatching {
            val sink = ByteArray(1024)
            var remaining = MAX_DRAIN_BYTES
            while (remaining > 0 && input.available() > 0) {
                val read = input.read(sink, 0, minOf(sink.size, remaining))
                if (read <= 0) break
                remaining -= read
            }
        }
    }

    // --- Minimal strict JSON serializer & command parser (zero external deps) ---

    private fun encodeStateJson(state: ConnectState): String = buildString(512) {
        append('{')
        appendJsonStringField("title", state.trackTitle)
        append(',')
        appendJsonStringField("artist", state.artist)
        append(',')
        appendJsonStringField("album", state.album)
        append(',')
        append("\"positionMs\":").append(state.positionMs.coerceAtLeast(0L))
        append(',')
        append("\"durationMs\":").append(state.durationMs.coerceAtLeast(0L))
        append(',')
        append("\"isPlaying\":").append(state.isPlaying)
        append(',')
        append("\"shuffled\":").append(state.shuffled)
        append(',')
        appendJsonStringField("repeatMode", state.repeatMode)
        append(',')
        append("\"liked\":").append(state.liked)
        append(",\"upNext\":[")
        state.upNext.forEachIndexed { idx, item ->
            if (idx > 0) append(',')
            append("{\"index\":").append(item.index)
            append(',')
            appendJsonStringField("title", item.title)
            append(',')
            appendJsonStringField("artist", item.artist)
            append(",\"durationMs\":").append(item.durationMs.coerceAtLeast(0L))
            append('}')
        }
        append("],")
        appendJsonStringField("activeLyricLine", state.activeLyricLine)
        append(',')
        appendJsonStringField("artworkUrl", state.artworkUrl)
        append('}')
    }

    private fun StringBuilder.appendJsonStringField(name: String, value: String?) {
        append('"').append(name).append("\":")
        if (value == null) {
            append("null")
        } else {
            append('"').append(escapeJson(value)).append('"')
        }
    }

    private fun escapeJson(value: String): String {
        val sb = StringBuilder(value.length + 8)
        for (i in value.indices) {
            when (val c = value[i]) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\b' -> sb.append("\\b")
                '\u000C' -> sb.append("\\f")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) {
                    sb.append(String.format(Locale.ROOT, "\\u%04x", c.code))
                } else {
                    sb.append(c)
                }
            }
        }
        return sb.toString()
    }

    private fun parseCommandPayload(body: ByteArray): ConnectCommand? {
        if (body.isEmpty()) return null
        val text = body.toString(Charsets.UTF_8)
        val obj = parseFlatJsonObject(text) ?: return null
        val cmdName = obj["command"] as? String ?: return null
        return when (cmdName) {
            "toggle_play" -> ConnectCommand.TogglePlay
            "next" -> ConnectCommand.Next
            "previous" -> ConnectCommand.Previous
            "toggle_shuffle" -> ConnectCommand.ToggleShuffle
            "cycle_repeat" -> ConnectCommand.CycleRepeat
            "toggle_like" -> ConnectCommand.ToggleLike
            "seek" -> {
                val pos = obj["positionMs"] as? Long ?: return null
                if (pos < 0L) return null
                ConnectCommand.Seek(pos)
            }
            "play_queue_index" -> {
                val idx = obj["index"] as? Long ?: return null
                if (idx < 0L || idx > Int.MAX_VALUE) return null
                ConnectCommand.PlayQueueIndex(idx.toInt())
            }
            else -> null
        }
    }

    /** Strict flat JSON object parser (strings, integers, booleans, null); rejects malformed JSON. */
    private fun parseFlatJsonObject(src: String): Map<String, Any?>? {
        var i = skipWs(src, 0)
        if (i >= src.length || src[i] != '{') return null
        i = skipWs(src, i + 1)
        val result = LinkedHashMap<String, Any?>()
        if (i < src.length && src[i] == '}') {
            return if (skipWs(src, i + 1) == src.length) result else null
        }
        while (true) {
            val (key, afterKey) = parseJsonString(src, i) ?: return null
            i = skipWs(src, afterKey)
            if (i >= src.length || src[i] != ':') return null
            i = skipWs(src, i + 1)
            val (value, afterVal) = parseJsonScalar(src, i) ?: return null
            result[key] = value
            i = skipWs(src, afterVal)
            if (i >= src.length) return null
            when (src[i]) {
                ',' -> i = skipWs(src, i + 1)
                '}' -> return if (skipWs(src, i + 1) == src.length) result else null
                else -> return null
            }
        }
    }

    private fun parseJsonString(src: String, start: Int): Pair<String, Int>? {
        if (start >= src.length || src[start] != '"') return null
        val sb = StringBuilder()
        var i = start + 1
        while (i < src.length) {
            val c = src[i]
            when {
                c == '"' -> return sb.toString() to (i + 1)
                c.code < 0x20 -> return null
                c == '\\' -> {
                    i++
                    if (i >= src.length) return null
                    when (src[i]) {
                        '"' -> sb.append('"')
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (i + 4 >= src.length) return null
                            val hex = src.substring(i + 1, i + 5)
                            val code = hex.toIntOrNull(16) ?: return null
                            sb.append(code.toChar())
                            i += 4
                        }
                        else -> return null
                    }
                    i++
                }
                else -> {
                    sb.append(c)
                    i++
                }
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
                var i = start
                if (src[i] == '-') i++
                val digitsStart = i
                while (i < src.length && src[i] in '0'..'9') i++
                if (i == digitsStart) return null
                // Reject floats/exponents/leading zeros like 01 for strict integer fields.
                if (i - digitsStart > 1 && src[digitsStart] == '0') return null
                if (i < src.length && (src[i] == '.' || src[i] == 'e' || src[i] == 'E')) return null
                val number = src.substring(start, i).toLongOrNull() ?: return null
                number to i
            }
            else -> null
        }
    }

    private fun skipWs(src: String, start: Int): Int {
        var i = start
        while (i < src.length && (src[i] == ' ' || src[i] == '\t' || src[i] == '\r' || src[i] == '\n')) {
            i++
        }
        return i
    }

    companion object {
        const val DEFAULT_PORT = 8742
        const val PIN_LENGTH = 6
        const val MAX_BODY_BYTES = 4096
        const val PIN_HEADER = "X-Sitara-Pin"

        private const val PROTOCOL_VERSION = 1
        private const val PIN_HEADER_LOWER = "x-sitara-pin"
        private const val MAX_HEADER_BYTES = 8192
        private const val MAX_DRAIN_BYTES = 65_536
        private const val BACKLOG = 16
        private const val CORE_WORKERS = 2
        private const val MAX_WORKERS = 8
        private const val WORKER_QUEUE_CAPACITY = 32
        private const val SOCKET_TIMEOUT_MS = 5_000
        private const val SHUTDOWN_TIMEOUT_MS = 2_000L
        private const val CONTENT_TYPE_JSON = "application/json; charset=utf-8"
        private const val CONTENT_TYPE_HTML = "text/html; charset=utf-8"
        private const val REMOTE_CSP =
            "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src https: http: data:;"

        private val EMPTY_BYTES = ByteArray(0)
        private val SECURE_RANDOM = SecureRandom()

        /** Generates a cryptographically secure 6-digit ASCII PIN. */
        fun generatePin(): String =
            String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000))

        /** Returns the device's first active non-loopback site-local IPv4 address, if any. */
        fun localIpv4Address(): String? = runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()

        private val REMOTE_HTML = """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>Sitara Connect</title>
<style>
:root{--bg:#0b0b0f;--surface:#14141c;--surface2:#1c1c27;--border:#272736;--ink:#f5f2ec;--muted:#9a96a6;--saffron:#f59e0b;--saffron-soft:rgba(245,158,11,.16);--danger:#f87171}
*{box-sizing:border-box;margin:0;padding:0}
body{background:radial-gradient(1200px 600px at 50% -10%,rgba(245,158,11,.14),transparent 60%),var(--bg);color:var(--ink);font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;min-height:100vh;display:flex;justify-content:center;padding:16px}
.shell{width:100%;max-width:920px;display:flex;flex-direction:column;gap:16px}
.top{display:flex;align-items:center;justify-content:space-between;padding:4px 2px}
.brand{display:flex;align-items:center;gap:10px;font-weight:700;letter-spacing:.02em;font-size:1.05rem}
.dot{width:10px;height:10px;border-radius:50%;background:var(--saffron);box-shadow:0 0 12px var(--saffron)}
.pill{background:var(--surface);border:1px solid var(--border);color:var(--muted);border-radius:999px;padding:6px 12px;font-size:.8rem;cursor:pointer}
.pill:hover{border-color:var(--saffron);color:var(--ink)}
.card{background:var(--surface);border:1px solid var(--border);border-radius:20px;padding:20px}
.pin-box{max-width:380px;margin:48px auto;text-align:center;display:flex;flex-direction:column;gap:14px}
.pin-box h1{font-size:1.35rem}
.pin-box p{color:var(--muted);font-size:.92rem;line-height:1.45}
.pin-input{background:var(--surface2);border:1px solid var(--border);color:var(--ink);border-radius:14px;padding:14px;font-size:1.6rem;letter-spacing:.35em;text-align:center;width:100%;outline:none}
.pin-input:focus{border-color:var(--saffron);box-shadow:0 0 0 3px var(--saffron-soft)}
.primary{background:var(--saffron);color:#110d04;border:none;border-radius:14px;padding:13px 18px;font-weight:700;font-size:.98rem;cursor:pointer}
.primary:active{transform:scale(.98)}
.err{color:var(--danger);font-size:.86rem;min-height:1.2em}
.grid{display:grid;grid-template-columns:1fr;gap:16px}
@media(min-width:740px){.grid{grid-template-columns:1.1fr .9fr;align-items:start}}
.cover-wrap{aspect-ratio:1/1;max-width:300px;width:100%;margin:0 auto 16px;border-radius:18px;overflow:hidden;border:1px solid var(--border);background:radial-gradient(circle at 30% 25%,rgba(245,158,11,.35),#18151f 70%);display:flex;align-items:center;justify-content:center}
.cover-wrap img{width:100%;height:100%;object-fit:cover;display:none}
.emblem{font-size:3rem;color:var(--saffron);opacity:.85;user-select:none}
.meta{text-align:center;margin-bottom:14px}
.title{font-size:1.25rem;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.sub{color:var(--muted);font-size:.92rem;margin-top:4px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.lyric-banner{background:var(--saffron-soft);border:1px solid rgba(245,158,11,.3);color:#fde68a;border-radius:12px;padding:10px 14px;text-align:center;font-size:.9rem;margin-bottom:14px;min-height:40px;display:flex;align-items:center;justify-content:center}
.scrub{display:flex;flex-direction:column;gap:6px;margin-bottom:16px}
input[type=range]{width:100%;accent-color:var(--saffron);cursor:pointer}
.times{display:flex;justify-content:space-between;color:var(--muted);font-size:.78rem;font-variant-numeric:tabular-nums}
.controls{display:flex;align-items:center;justify-content:space-between;gap:8px}
.btn{background:var(--surface2);border:1px solid var(--border);color:var(--ink);border-radius:14px;min-width:44px;height:44px;padding:0 12px;font-size:.95rem;cursor:pointer;display:inline-flex;align-items:center;justify-content:center}
.btn:hover{border-color:var(--saffron)}
.btn.active{background:var(--saffron-soft);border-color:var(--saffron);color:var(--saffron)}
.play-btn{width:60px;height:60px;border-radius:50%;background:var(--saffron);color:#110d04;border:none;font-size:1.35rem;font-weight:700;cursor:pointer;box-shadow:0 6px 24px rgba(245,158,11,.32)}
.tabs{display:flex;gap:8px;margin-bottom:12px}
.tab{flex:1;background:var(--surface2);border:1px solid var(--border);color:var(--muted);border-radius:12px;padding:9px;font-weight:600;cursor:pointer}
.tab.active{background:var(--saffron-soft);border-color:var(--saffron);color:var(--saffron)}
.queue{list-style:none;display:flex;flex-direction:column;gap:8px;max-height:420px;overflow:auto}
.q-item{background:var(--surface2);border:1px solid var(--border);border-radius:12px;padding:10px 12px;cursor:pointer;display:flex;justify-content:space-between;align-items:center;gap:10px}
.q-item:hover{border-color:var(--saffron)}
.q-title{font-size:.92rem;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.q-artist{font-size:.8rem;color:var(--muted);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.q-dur{font-size:.78rem;color:var(--muted);font-variant-numeric:tabular-nums}
.lyrics-panel{min-height:220px;display:flex;align-items:center;justify-content:center;text-align:center;font-size:1.15rem;line-height:1.6;color:#fde68a;padding:16px}
.hidden{display:none!important}
</style>
</head>
<body>
<div class="shell">
  <header class="top">
    <div class="brand"><span class="dot"></span><span>Sitara Connect</span></div>
    <button id="lockBtn" class="pill hidden" type="button">Lock</button>
  </header>

  <section id="pinGate" class="card pin-box">
    <h1>Connect to Sitara</h1>
    <p>Enter the 6-digit PIN shown in Sitara on your device to control playback over Wi-Fi.</p>
    <input id="pinInput" class="pin-input" type="password" inputmode="numeric" maxlength="6" autocomplete="off" placeholder="••••••">
    <button id="unlockBtn" class="primary" type="button">Unlock Remote</button>
    <div id="pinErr" class="err"></div>
  </section>

  <main id="remote" class="grid hidden">
    <section class="card">
      <div class="cover-wrap">
        <img id="coverImg" alt="Cover art">
        <span id="coverEmblem" class="emblem">&#9733;</span>
      </div>
      <div class="meta">
        <div id="trackTitle" class="title">Nothing playing</div>
        <div id="trackSub" class="sub">Pick a song in Sitara</div>
      </div>
      <div id="lyricBanner" class="lyric-banner hidden"></div>
      <div class="scrub">
        <input id="scrubber" type="range" min="0" max="1000" value="0">
        <div class="times"><span id="posTxt">0:00</span><span id="durTxt">0:00</span></div>
      </div>
      <div class="controls">
        <button id="shuffleBtn" class="btn" type="button" title="Shuffle">Shuf</button>
        <button id="prevBtn" class="btn" type="button" title="Previous">&#9198;</button>
        <button id="playBtn" class="play-btn" type="button" title="Play / Pause">&#9654;</button>
        <button id="nextBtn" class="btn" type="button" title="Next">&#9197;</button>
        <button id="repeatBtn" class="btn" type="button" title="Repeat">Rep</button>
        <button id="likeBtn" class="btn" type="button" title="Like">&#9825;</button>
      </div>
    </section>

    <section class="card">
      <div class="tabs">
        <button id="tabQueue" class="tab active" type="button">Up Next</button>
        <button id="tabLyrics" class="tab" type="button">Lyrics</button>
      </div>
      <ul id="queueList" class="queue"></ul>
      <div id="lyricsPanel" class="lyrics-panel hidden">No active lyrics</div>
    </section>
  </main>
</div>
<script>
(function(){
  var pin = sessionStorage.getItem('sitara_pin') || '';
  var pollTimer = null;
  var dragging = false;
  var currentDuration = 0;

  var pinGate = document.getElementById('pinGate');
  var remote = document.getElementById('remote');
  var lockBtn = document.getElementById('lockBtn');
  var pinInput = document.getElementById('pinInput');
  var unlockBtn = document.getElementById('unlockBtn');
  var pinErr = document.getElementById('pinErr');
  var coverImg = document.getElementById('coverImg');
  var coverEmblem = document.getElementById('coverEmblem');
  var trackTitle = document.getElementById('trackTitle');
  var trackSub = document.getElementById('trackSub');
  var lyricBanner = document.getElementById('lyricBanner');
  var scrubber = document.getElementById('scrubber');
  var posTxt = document.getElementById('posTxt');
  var durTxt = document.getElementById('durTxt');
  var shuffleBtn = document.getElementById('shuffleBtn');
  var prevBtn = document.getElementById('prevBtn');
  var playBtn = document.getElementById('playBtn');
  var nextBtn = document.getElementById('nextBtn');
  var repeatBtn = document.getElementById('repeatBtn');
  var likeBtn = document.getElementById('likeBtn');
  var tabQueue = document.getElementById('tabQueue');
  var tabLyrics = document.getElementById('tabLyrics');
  var queueList = document.getElementById('queueList');
  var lyricsPanel = document.getElementById('lyricsPanel');

  function fmt(ms){
    var total = Math.max(0, Math.floor((ms || 0) / 1000));
    var m = Math.floor(total / 60);
    var s = total % 60;
    return m + ':' + (s < 10 ? '0' : '') + s;
  }

  function showGate(msg){
    if(pollTimer){ clearInterval(pollTimer); pollTimer = null; }
    pin = '';
    sessionStorage.removeItem('sitara_pin');
    pinGate.classList.remove('hidden');
    remote.classList.add('hidden');
    lockBtn.classList.add('hidden');
    pinErr.textContent = msg || '';
  }

  function showRemote(){
    pinGate.classList.add('hidden');
    remote.classList.remove('hidden');
    lockBtn.classList.remove('hidden');
    if(!pollTimer){ pollTimer = setInterval(function(){ if(!document.hidden) fetchState(); }, 1000); }
  }

  function render(st){
    trackTitle.textContent = st.title || 'Nothing playing';
    var parts = [];
    if(st.artist) parts.push(st.artist);
    if(st.album) parts.push(st.album);
    trackSub.textContent = parts.join(' \u00B7 ') || 'Sitara';

    if(st.artworkUrl){
      if(coverImg.src !== st.artworkUrl) coverImg.src = st.artworkUrl;
      coverImg.style.display = 'block';
      coverEmblem.style.display = 'none';
    } else {
      coverImg.style.display = 'none';
      coverEmblem.style.display = 'block';
    }

    currentDuration = st.durationMs || 0;
    scrubber.max = String(Math.max(1, currentDuration));
    if(!dragging){
      scrubber.value = String(Math.min(currentDuration, st.positionMs || 0));
      posTxt.textContent = fmt(st.positionMs);
    }
    durTxt.textContent = fmt(currentDuration);

    playBtn.innerHTML = st.isPlaying ? '&#10074;&#10074;' : '&#9654;';
    shuffleBtn.classList.toggle('active', !!st.shuffled);
    repeatBtn.classList.toggle('active', st.repeatMode && st.repeatMode !== 'OFF');
    repeatBtn.textContent = st.repeatMode === 'ONE' ? 'Rep 1' : (st.repeatMode === 'ALL' ? 'Rep All' : 'Rep');
    likeBtn.classList.toggle('active', !!st.liked);
    likeBtn.innerHTML = st.liked ? '&#9829;' : '&#9825;';

    if(st.activeLyricLine){
      lyricBanner.textContent = st.activeLyricLine;
      lyricBanner.classList.remove('hidden');
      lyricsPanel.textContent = st.activeLyricLine;
    } else {
      lyricBanner.classList.add('hidden');
      lyricsPanel.textContent = 'No synced lyrics active';
    }

    queueList.textContent = '';
    var list = st.upNext || [];
    if(list.length === 0){
      var empty = document.createElement('li');
      empty.className = 'q-artist';
      empty.textContent = 'Queue is empty';
      queueList.appendChild(empty);
    } else {
      for(var i = 0; i < list.length; i++){
        (function(item){
          var li = document.createElement('li');
          li.className = 'q-item';
          var left = document.createElement('div');
          left.style.minWidth = '0';
          var t = document.createElement('div');
          t.className = 'q-title';
          t.textContent = item.title || '';
          var a = document.createElement('div');
          a.className = 'q-artist';
          a.textContent = item.artist || '';
          left.appendChild(t);
          left.appendChild(a);
          var d = document.createElement('span');
          d.className = 'q-dur';
          d.textContent = fmt(item.durationMs);
          li.appendChild(left);
          li.appendChild(d);
          li.addEventListener('click', function(){ sendCmd({command:'play_queue_index', index: item.index}); });
          queueList.appendChild(li);
        })(list[i]);
      }
    }
  }

  function fetchState(isUnlock){
    return fetch('/api/state', { headers: { 'X-Sitara-Pin': pin } }).then(function(res){
      if(res.status === 401){
        showGate(isUnlock ? 'Incorrect PIN. Check Sitara and try again.' : 'Session locked. Re-enter PIN.');
        return;
      }
      if(!res.ok) return;
      return res.json().then(function(data){
        sessionStorage.setItem('sitara_pin', pin);
        showRemote();
        render(data);
      });
    }).catch(function(){
      if(isUnlock) pinErr.textContent = 'Could not reach Sitara on this network.';
    });
  }

  function sendCmd(payload){
    fetch('/api/command', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Sitara-Pin': pin },
      body: JSON.stringify(payload)
    }).then(function(res){
      if(res.status === 401){ showGate('Session expired.'); return; }
      if(res.ok) fetchState(false);
    }).catch(function(){});
  }

  function tryUnlock(){
    var entered = (pinInput.value || '').trim();
    if(entered.length !== 6){ pinErr.textContent = 'Enter all 6 digits.'; return; }
    pinErr.textContent = '';
    pin = entered;
    fetchState(true);
  }

  unlockBtn.addEventListener('click', tryUnlock);
  pinInput.addEventListener('keydown', function(e){ if(e.key === 'Enter') tryUnlock(); });
  lockBtn.addEventListener('click', function(){ showGate(''); });
  playBtn.addEventListener('click', function(){ sendCmd({command:'toggle_play'}); });
  prevBtn.addEventListener('click', function(){ sendCmd({command:'previous'}); });
  nextBtn.addEventListener('click', function(){ sendCmd({command:'next'}); });
  shuffleBtn.addEventListener('click', function(){ sendCmd({command:'toggle_shuffle'}); });
  repeatBtn.addEventListener('click', function(){ sendCmd({command:'cycle_repeat'}); });
  likeBtn.addEventListener('click', function(){ sendCmd({command:'toggle_like'}); });

  scrubber.addEventListener('input', function(){ dragging = true; posTxt.textContent = fmt(Number(scrubber.value)); });
  scrubber.addEventListener('change', function(){
    dragging = false;
    sendCmd({command:'seek', positionMs: Math.round(Number(scrubber.value))});
  });

  tabQueue.addEventListener('click', function(){
    tabQueue.classList.add('active'); tabLyrics.classList.remove('active');
    queueList.classList.remove('hidden'); lyricsPanel.classList.add('hidden');
  });
  tabLyrics.addEventListener('click', function(){
    tabLyrics.classList.add('active'); tabQueue.classList.remove('active');
    lyricsPanel.classList.remove('hidden'); queueList.classList.add('hidden');
  });

  if(pin.length === 6){ fetchState(false); }
})();
</script>
</body>
</html>
        """.trimIndent()
    }
}
