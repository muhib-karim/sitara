package app.sitara.music.core.player

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SitaraConnectServerTest {
    private val commands = CopyOnWriteArrayList<ConnectCommand>()
    private val queueAdds = CopyOnWriteArrayList<ConnectQueueAddRequest>()
    private var fakeEpochMs = 1_700_000_000_000L
    private var state = ConnectState(
        trackTitle = "Starlight \"Live\"",
        artist = "Sitara & Friends",
        album = "Obsidian Nights",
        positionMs = 42_000L,
        durationMs = 215_000L,
        isPlaying = true,
        shuffled = true,
        repeatMode = "ALL",
        liked = true,
        upNext = listOf(
            ConnectQueueItem(index = 0, title = "Saffron Dawn", artist = "Anoushka", durationMs = 180_000L),
            ConnectQueueItem(index = 1, title = "Monsoon Rain", artist = "Arijit", durationMs = 240_000L),
        ),
        activeLyricLine = "আমার সোনার বাংলা",
    )

    private lateinit var server: SitaraConnectServer

    @Before
    fun setUp() {
        commands.clear()
        queueAdds.clear()
        server = SitaraConnectServer(
            stateProvider = { state },
            commandHandler = { commands.add(it) },
            bindAddress = InetAddress.getByName("127.0.0.1"),
            port = 0,
            pin = TEST_PIN,
            queueAddHandler = { queueAdds.add(it); true },
            clock = { fakeEpochMs },
        )
        server.start()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    private data class HttpResponse(val code: Int, val contentType: String?, val body: String)

    private fun request(
        method: String,
        path: String,
        pin: String? = null,
        body: String? = null,
    ): HttpResponse {
        val url = URI.create("http://127.0.0.1:${server.boundPort}$path").toURL()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 3_000
            readTimeout = 3_000
            if (pin != null) setRequestProperty(SitaraConnectServer.PIN_HEADER, pin)
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        val code = conn.responseCode
        val stream = if (code in 200..399) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        val contentType = conn.contentType
        conn.disconnect()
        return HttpResponse(code, contentType, text)
    }

    private fun rawExchange(payload: String): String {
        Socket("127.0.0.1", server.boundPort).use { socket ->
            socket.soTimeout = 3_000
            socket.getOutputStream().apply {
                write(payload.toByteArray(Charsets.ISO_8859_1))
                flush()
            }
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            val input = socket.getInputStream()
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                out.write(buf, 0, n)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    @Test
    fun `health endpoint answers 200 without authentication and leaks no user state`() {
        val res = request("GET", "/api/health")

        assertEquals(200, res.code)
        assertEquals("""{"app":"sitara","protocol":1}""", res.body)
        assertFalse(res.body.contains(TEST_PIN))
        assertFalse(res.body.contains("Starlight"))
    }

    @Test
    fun `root endpoint serves self-contained Sitara Connect HTML remote`() {
        val res = request("GET", "/")

        assertEquals(200, res.code)
        assertTrue(res.contentType?.startsWith("text/html") == true)
        assertTrue(res.body.contains("Sitara Connect"))
        assertTrue(res.body.contains("/api/state"))
        assertTrue(res.body.contains("/api/command"))
        assertTrue(res.body.contains("/api/jam"))
        assertTrue(res.body.contains("/api/queue/add"))
        assertTrue(res.body.contains("X-Sitara-Pin"))
    }

    @Test
    fun `state and command endpoints reject missing or wrong PIN with 401`() {
        assertEquals(401, request("GET", "/api/state").code)
        assertEquals(401, request("GET", "/api/state", pin = "000000").code)
        assertEquals(401, request("GET", "/api/state", pin = "12345").code)
        assertEquals(401, request("POST", "/api/command", body = """{"command":"toggle_play"}""").code)
        assertEquals(401, request("POST", "/api/command", pin = "999999", body = """{"command":"toggle_play"}""").code)
        assertTrue(commands.isEmpty())
    }

    @Test
    fun `state endpoint returns properly escaped JSON snapshot with valid PIN`() {
        val res = request("GET", "/api/state", pin = TEST_PIN)

        assertEquals(200, res.code)
        assertTrue(res.contentType?.startsWith("application/json") == true)
        assertTrue(res.body.contains(""""title":"Starlight \"Live\"""""))
        assertTrue(res.body.contains(""""artist":"Sitara & Friends""""))
        assertTrue(res.body.contains(""""album":"Obsidian Nights""""))
        assertTrue(res.body.contains(""""positionMs":42000"""))
        assertTrue(res.body.contains(""""durationMs":215000"""))
        assertTrue(res.body.contains(""""isPlaying":true"""))
        assertTrue(res.body.contains(""""shuffled":true"""))
        assertTrue(res.body.contains(""""repeatMode":"ALL""""))
        assertTrue(res.body.contains(""""liked":true"""))
        assertTrue(res.body.contains(""""title":"Saffron Dawn""""))
        assertTrue(res.body.contains(""""activeLyricLine":"আমার সোনার বাংলা""""))
    }

    @Test
    fun `command endpoint dispatches all allowlisted commands with valid PIN`() {
        val payloads = listOf(
            """{"command":"toggle_play"}""",
            """{"command":"next"}""",
            """{"command":"previous"}""",
            """{"command":"toggle_shuffle"}""",
            """{"command":"cycle_repeat"}""",
            """{"command":"toggle_like"}""",
            """{"command":"seek","positionMs":98500}""",
            """{"command":"play_queue_index","index":1}""",
        )

        for (payload in payloads) {
            val res = request("POST", "/api/command", pin = TEST_PIN, body = payload)
            assertEquals("Payload $payload failed", 200, res.code)
            assertEquals("""{"ok":true}""", res.body)
        }

        assertEquals(
            listOf(
                ConnectCommand.TogglePlay,
                ConnectCommand.Next,
                ConnectCommand.Previous,
                ConnectCommand.ToggleShuffle,
                ConnectCommand.CycleRepeat,
                ConnectCommand.ToggleLike,
                ConnectCommand.Seek(98_500L),
                ConnectCommand.PlayQueueIndex(1),
            ),
            commands.toList(),
        )
    }

    @Test
    fun `rejects unknown commands, invalid arguments, oversized bodies, wrong methods and malformed HTTP`() {
        // Non-allowlisted command
        assertEquals(400, request("POST", "/api/command", pin = TEST_PIN, body = """{"command":"shutdown"}""").code)
        // Missing or negative arguments
        assertEquals(400, request("POST", "/api/command", pin = TEST_PIN, body = """{"command":"seek"}""").code)
        assertEquals(400, request("POST", "/api/command", pin = TEST_PIN, body = """{"command":"seek","positionMs":-5}""").code)
        assertEquals(400, request("POST", "/api/command", pin = TEST_PIN, body = """{"command":"play_queue_index","index":-1}""").code)
        // Malformed JSON
        assertEquals(400, request("POST", "/api/command", pin = TEST_PIN, body = """{not valid json""").code)
        assertEquals(400, request("POST", "/api/command", pin = TEST_PIN, body = """[]""").code)
        // Oversized payload (> 4KB)
        val oversized = """{"command":"toggle_play","pad":"${"x".repeat(5000)}"}"""
        assertEquals(413, request("POST", "/api/command", pin = TEST_PIN, body = oversized).code)
        // Wrong method & unknown route
        assertEquals(405, request("POST", "/api/health").code)
        assertEquals(405, request("GET", "/api/command", pin = TEST_PIN).code)
        assertEquals(404, request("GET", "/api/unknown", pin = TEST_PIN).code)

        // Malformed raw HTTP framing
        val badLine = rawExchange("GARBAGE\r\n\r\n")
        assertTrue(badLine.startsWith("HTTP/1.1 400 "))

        val badHeader = rawExchange("GET /api/health HTTP/1.1\r\nInvalidHeaderLine\r\n\r\n")
        assertTrue(badHeader.startsWith("HTTP/1.1 400 "))

        val chunked = rawExchange("POST /api/command HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n")
        assertTrue(chunked.startsWith("HTTP/1.1 400 "))

        assertTrue(commands.isEmpty())
    }

    @Test
    fun `generates 6-digit random PIN by default and transitions lifecycle status cleanly on start and stop`() {
        val ephemeral = SitaraConnectServer(
            stateProvider = { ConnectState() },
            commandHandler = {},
            bindAddress = InetAddress.getByName("127.0.0.1"),
            port = 0,
        )
        assertEquals(6, ephemeral.pin.length)
        assertTrue(ephemeral.pin.all { it in '0'..'9' })
        assertFalse(ephemeral.isRunning)
        assertEquals(-1, ephemeral.boundPort)
        assertNull(ephemeral.status.value.url)

        ephemeral.start()
        assertTrue(ephemeral.isRunning)
        assertTrue(ephemeral.boundPort > 0)
        assertEquals("http://127.0.0.1:${ephemeral.boundPort}", ephemeral.status.value.url)
        assertEquals(ephemeral.pin, ephemeral.status.value.pin)

        ephemeral.stop()
        assertFalse(ephemeral.isRunning)
        assertEquals(-1, ephemeral.boundPort)
        assertFalse(ephemeral.status.value.running)
        assertNull(ephemeral.status.value.url)
    }

    @Test
    fun `jam endpoint requires PIN and returns jam sync payload with clock and guests`() {
        assertEquals(401, request("GET", "/api/jam").code)
        assertEquals(405, request("POST", "/api/jam", pin = TEST_PIN).code)

        val res = request("GET", "/api/jam", pin = TEST_PIN)
        assertEquals(200, res.code)
        assertTrue(res.body.contains(""""jamProtocol":2"""))
        assertTrue(res.body.contains(""""serverEpochMs":1700000000000"""))
        assertTrue(res.body.contains(""""positionMs":42000"""))
        assertTrue(res.body.contains(""""isPlaying":true"""))
        assertTrue(res.body.contains(""""trackTitle":"Starlight \"Live\"""""))
        assertTrue(res.body.contains(""""artist":"Sitara & Friends""""))
        assertTrue(res.body.contains(""""guestsCount":1"""))
        assertTrue(res.body.contains(""""upNext":["""))
    }

    @Test
    fun `queue add endpoint validates PIN and payload and dispatches query or title artist`() {
        assertEquals(401, request("POST", "/api/queue/add", body = """{"query":"test"}""").code)
        assertEquals(405, request("GET", "/api/queue/add", pin = TEST_PIN).code)
        assertEquals(400, request("POST", "/api/queue/add", pin = TEST_PIN, body = """{"guest":"Maya"}""").code)
        assertEquals(400, request("POST", "/api/queue/add", pin = TEST_PIN, body = """{bad""").code)

        val byQuery = request("POST", "/api/queue/add", pin = TEST_PIN, body = """{"query":"Xefer Niye Jabe Ki","guest":"Maya"}""")
        assertEquals(200, byQuery.code)
        assertTrue(byQuery.body.contains(""""ok":true"""))

        val byFields = request("POST", "/api/queue/add", pin = TEST_PIN, body = """{"title":"Bohemian Rhapsody","artist":"Queen","guest":"Rafi"}""")
        assertEquals(200, byFields.code)

        assertEquals(
            listOf(
                ConnectQueueAddRequest(query = "Xefer Niye Jabe Ki", guest = "Maya"),
                ConnectQueueAddRequest(query = "Queen Bohemian Rhapsody", title = "Bohemian Rhapsody", artist = "Queen", guest = "Rafi"),
            ),
            queueAdds.toList(),
        )
    }

    private companion object {
        const val TEST_PIN = "482915"
    }
}
