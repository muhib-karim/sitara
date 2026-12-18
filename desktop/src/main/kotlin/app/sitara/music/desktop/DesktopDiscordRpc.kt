package app.sitara.music.desktop

import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonWriter
import java.io.Closeable
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import java.util.UUID

interface DiscordIpcTransport : Closeable {
    fun writePacket(opcode: Int, payloadJson: String)
}

class DesktopDiscordRpc(
    private val clientId: String = DEFAULT_CLIENT_ID,
    private val osName: String = System.getProperty("os.name").orEmpty(),
    private val env: Map<String, String> = System.getenv(),
    private val pidProvider: () -> Long = { runCatching { ProcessHandle.current().pid() }.getOrDefault(1L) },
    private val transportFactory: (String, Map<String, String>) -> DiscordIpcTransport? = ::openDefaultTransport,
) : Closeable {
    @Volatile private var transport: DiscordIpcTransport? = null
    @Volatile private var handshaken = false
    @Volatile private var lastAttemptMs = 0L

    @Synchronized
    fun updatePresence(title: String, artist: String, album: String, isPlaying: Boolean, positionMs: Long, durationMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        val active = ensureConnected(nowMs) ?: return false
        return try {
            active.writePacket(OPCODE_FRAME, buildSetActivityJson(pidProvider(), title, artist, album, isPlaying, positionMs, durationMs, nowMs))
            true
        } catch (_: Exception) {
            closeTransport(); false
        }
    }

    @Synchronized
    fun clearPresence(nowMs: Long = System.currentTimeMillis()): Boolean {
        val active = transport ?: return false
        return try {
            active.writePacket(OPCODE_FRAME, buildClearActivityJson(pidProvider(), nowMs))
            true
        } catch (_: Exception) {
            closeTransport(); false
        }
    }

    @Synchronized
    override fun close() = closeTransport()

    private fun ensureConnected(nowMs: Long): DiscordIpcTransport? {
        if (transport != null && handshaken) return transport
        if (nowMs - lastAttemptMs < RECONNECT_COOLDOWN_MS) return null
        lastAttemptMs = nowMs; closeTransport()
        val opened = runCatching { transportFactory(osName, env) }.getOrNull() ?: return null
        return try {
            opened.writePacket(OPCODE_HANDSHAKE, buildHandshakeJson(clientId))
            transport = opened; handshaken = true; opened
        } catch (_: Exception) {
            runCatching { opened.close() }; null
        }
    }

    private fun closeTransport() {
        handshaken = false; val cur = transport; transport = null; runCatching { cur?.close() }
    }

    companion object {
        const val DEFAULT_CLIENT_ID = "1298746123987419136"
        const val OPCODE_HANDSHAKE = 0
        const val OPCODE_FRAME = 1
        private const val RECONNECT_COOLDOWN_MS = 15_000L

        private fun jsonObj(vararg pairs: Pair<String, Any?>) = JsonObject().apply { pairs.forEach { (k, v) -> if (v != null) put(k, v) } }

        fun encodePacket(opcode: Int, json: String): ByteArray {
            val body = json.toByteArray(StandardCharsets.UTF_8)
            return ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN).putInt(opcode).putInt(body.size).put(body).array()
        }

        fun decodeHeader(header: ByteArray): Pair<Int, Int>? =
            if (header.size < 8) null else ByteBuffer.wrap(header, 0, 8).order(ByteOrder.LITTLE_ENDIAN).let { it.int to it.int }

        fun buildHandshakeJson(clientId: String = DEFAULT_CLIENT_ID): String = JsonWriter.string(jsonObj("v" to 1, "client_id" to clientId))

        fun buildSetActivityJson(pid: Long, title: String, artist: String, album: String, isPlaying: Boolean, positionMs: Long, durationMs: Long, nowMs: Long = System.currentTimeMillis(), nonce: String = UUID.randomUUID().toString()): String {
            val details = title.ifBlank { "Sitara v7.0" }.take(128)
            val state = buildString {
                append(if (isPlaying) artist.ifBlank { "Listening" } else "Paused · ${artist.ifBlank { "Sitara" }}")
                if (album.isNotBlank()) append(" · $album")
            }.take(128)
            val timestamps = if (isPlaying && durationMs > 0L) {
                val startSec = ((nowMs - positionMs.coerceIn(0L, durationMs)) / 1_000L).coerceAtLeast(0L)
                jsonObj("start" to startSec, "end" to startSec + (durationMs / 1_000L).coerceAtLeast(1L))
            } else {
                null
            }
            val activity = jsonObj(
                "details" to details,
                "state" to state,
                "assets" to jsonObj("large_image" to "sitara_star_gold", "large_text" to "Sitara v7.0", "small_image" to if (isPlaying) "status_playing" else "status_paused", "small_text" to if (isPlaying) "Playing" else "Paused"),
                "timestamps" to timestamps,
            )
            return JsonWriter.string(jsonObj("cmd" to "SET_ACTIVITY", "args" to jsonObj("pid" to pid, "activity" to activity), "nonce" to nonce))
        }

        fun buildClearActivityJson(pid: Long, nowMs: Long = System.currentTimeMillis()): String =
            JsonWriter.string(jsonObj("cmd" to "SET_ACTIVITY", "args" to jsonObj("pid" to pid), "nonce" to "clear-$nowMs"))

        fun candidateSocketPaths(osName: String = System.getProperty("os.name").orEmpty(), env: Map<String, String> = System.getenv()): List<String> {
            if (osName.contains("win", ignoreCase = true)) return (0..9).map { "\\\\.\\pipe\\discord-ipc-$it" }
            val bases = listOfNotNull(env["XDG_RUNTIME_DIR"]?.takeIf(String::isNotBlank), env["TMPDIR"]?.takeIf(String::isNotBlank), "/tmp").distinct()
            return buildList {
                for (base in bases) {
                    for (i in 0..9) add(Paths.get(base, "discord-ipc-$i").toString())
                    add(Paths.get(base, "app", "com.discordapp.Discord", "discord-ipc-0").toString())
                }
            }
        }

        fun openDefaultTransport(osName: String, env: Map<String, String>): DiscordIpcTransport? {
            val win = osName.contains("win", ignoreCase = true)
            for (candidate in candidateSocketPaths(osName, env)) {
                if (win) {
                    val pipe = runCatching { RandomAccessFile(candidate, "rw") }.getOrNull() ?: continue
                    return object : DiscordIpcTransport {
                        override fun writePacket(opcode: Int, payloadJson: String) = pipe.write(encodePacket(opcode, payloadJson))
                        override fun close() = pipe.close()
                    }
                }
                val path = Paths.get(candidate)
                if (!Files.exists(path)) continue
                val ch = runCatching { SocketChannel.open(StandardProtocolFamily.UNIX).apply { connect(UnixDomainSocketAddress.of(path)) } }.getOrNull() ?: continue
                return object : DiscordIpcTransport {
                    override fun writePacket(opcode: Int, payloadJson: String) {
                        val buf = ByteBuffer.wrap(encodePacket(opcode, payloadJson))
                        while (buf.hasRemaining()) ch.write(buf)
                    }
                    override fun close() = ch.close()
                }
            }
            return null
        }
    }
}
