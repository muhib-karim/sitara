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
import java.nio.file.Path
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
    @Volatile
    private var transport: DiscordIpcTransport? = null

    @Volatile
    private var handshaken = false

    @Volatile
    private var lastAttemptMs = 0L

    @Synchronized
    fun updatePresence(
        title: String,
        artist: String,
        album: String,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val active = ensureConnected(nowMs) ?: return false
        return try {
            val json = buildSetActivityJson(
                pid = pidProvider(),
                title = title,
                artist = artist,
                album = album,
                isPlaying = isPlaying,
                positionMs = positionMs,
                durationMs = durationMs,
                nowMs = nowMs,
            )
            active.writePacket(OPCODE_FRAME, json)
            true
        } catch (_: Exception) {
            closeTransport()
            false
        }
    }

    @Synchronized
    fun clearPresence(nowMs: Long = System.currentTimeMillis()): Boolean {
        val active = transport ?: return false
        return try {
            active.writePacket(OPCODE_FRAME, buildClearActivityJson(pidProvider(), nowMs))
            true
        } catch (_: Exception) {
            closeTransport()
            false
        }
    }

    @Synchronized
    override fun close() {
        closeTransport()
    }

    private fun ensureConnected(nowMs: Long): DiscordIpcTransport? {
        if (transport != null && handshaken) return transport
        if (nowMs - lastAttemptMs < RECONNECT_COOLDOWN_MS) return null
        lastAttemptMs = nowMs
        closeTransport()
        val opened = runCatching { transportFactory(osName, env) }.getOrNull() ?: return null
        return try {
            opened.writePacket(OPCODE_HANDSHAKE, buildHandshakeJson(clientId))
            transport = opened
            handshaken = true
            opened
        } catch (_: Exception) {
            runCatching { opened.close() }
            null
        }
    }

    private fun closeTransport() {
        handshaken = false
        val current = transport
        transport = null
        runCatching { current?.close() }
    }

    companion object {
        const val DEFAULT_CLIENT_ID = "1298746123987419136"
        const val OPCODE_HANDSHAKE = 0
        const val OPCODE_FRAME = 1
        private const val RECONNECT_COOLDOWN_MS = 15_000L

        fun encodePacket(opcode: Int, json: String): ByteArray {
            val body = json.toByteArray(StandardCharsets.UTF_8)
            val buf = ByteBuffer.allocate(8 + body.size).order(ByteOrder.LITTLE_ENDIAN)
            buf.putInt(opcode)
            buf.putInt(body.size)
            buf.put(body)
            return buf.array()
        }

        fun decodeHeader(header: ByteArray): Pair<Int, Int>? {
            if (header.size < 8) return null
            val buf = ByteBuffer.wrap(header, 0, 8).order(ByteOrder.LITTLE_ENDIAN)
            return buf.int to buf.int
        }

        fun buildHandshakeJson(clientId: String = DEFAULT_CLIENT_ID): String = JsonWriter.string(
            JsonObject().apply {
                put("v", 1)
                put("client_id", clientId)
            },
        )

        fun buildSetActivityJson(
            pid: Long,
            title: String,
            artist: String,
            album: String,
            isPlaying: Boolean,
            positionMs: Long,
            durationMs: Long,
            nowMs: Long = System.currentTimeMillis(),
            nonce: String = UUID.randomUUID().toString(),
        ): String {
            val detailsText = title.ifBlank { "Sitara v5.0" }.take(128)
            val stateText = buildString {
                append(if (isPlaying) artist.ifBlank { "Listening" } else "Paused · ${artist.ifBlank { "Sitara" }}")
                if (album.isNotBlank()) {
                    append(" · ")
                    append(album)
                }
            }.take(128)
            val activity = JsonObject().apply {
                put("details", detailsText)
                put("state", stateText)
                put(
                    "assets",
                    JsonObject().apply {
                        put("large_image", "sitara_star_gold")
                        put("large_text", "Sitara v5.0")
                        put("small_image", if (isPlaying) "status_playing" else "status_paused")
                        put("small_text", if (isPlaying) "Playing" else "Paused")
                    },
                )
                if (isPlaying && durationMs > 0L) {
                    val startSec = ((nowMs - positionMs.coerceIn(0L, durationMs)) / 1_000L).coerceAtLeast(0L)
                    val endSec = startSec + (durationMs / 1_000L).coerceAtLeast(1L)
                    put(
                        "timestamps",
                        JsonObject().apply {
                            put("start", startSec)
                            put("end", endSec)
                        },
                    )
                }
            }
            return JsonWriter.string(
                JsonObject().apply {
                    put("cmd", "SET_ACTIVITY")
                    put(
                        "args",
                        JsonObject().apply {
                            put("pid", pid)
                            put("activity", activity)
                        },
                    )
                    put("nonce", nonce)
                },
            )
        }

        fun buildClearActivityJson(pid: Long, nowMs: Long = System.currentTimeMillis()): String = JsonWriter.string(
            JsonObject().apply {
                put("cmd", "SET_ACTIVITY")
                put(
                    "args",
                    JsonObject().apply {
                        put("pid", pid)
                    },
                )
                put("nonce", "clear-$nowMs")
            },
        )

        fun candidateSocketPaths(
            osName: String = System.getProperty("os.name").orEmpty(),
            env: Map<String, String> = System.getenv(),
        ): List<String> {
            if (osName.contains("win", ignoreCase = true)) {
                return (0..9).map { "\\\\.\\pipe\\discord-ipc-$it" }
            }
            val bases = listOfNotNull(
                env["XDG_RUNTIME_DIR"]?.takeIf(String::isNotBlank),
                env["TMPDIR"]?.takeIf(String::isNotBlank),
                "/tmp",
            ).distinct()
            return buildList {
                for (base in bases) {
                    for (i in 0..9) {
                        add(Paths.get(base, "discord-ipc-$i").toString())
                    }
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
                        override fun writePacket(opcode: Int, payloadJson: String) {
                            pipe.write(encodePacket(opcode, payloadJson))
                        }

                        override fun close() = pipe.close()
                    }
                }
                val path: Path = Paths.get(candidate)
                if (!Files.exists(path)) continue
                val ch = runCatching {
                    SocketChannel.open(StandardProtocolFamily.UNIX).apply {
                        connect(UnixDomainSocketAddress.of(path))
                    }
                }.getOrNull() ?: continue
                return object : DiscordIpcTransport {
                    override fun writePacket(opcode: Int, payloadJson: String) {
                        val bytes = encodePacket(opcode, payloadJson)
                        val buf = ByteBuffer.wrap(bytes)
                        while (buf.hasRemaining()) {
                            ch.write(buf)
                        }
                    }

                    override fun close() = ch.close()
                }
            }
            return null
        }
    }
}
