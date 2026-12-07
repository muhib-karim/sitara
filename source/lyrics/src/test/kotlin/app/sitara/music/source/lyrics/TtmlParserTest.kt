package app.sitara.music.source.lyrics

import app.sitara.music.core.model.LyricVoice
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TtmlParserTest {
    @Test
    fun `parses word-synced ttml with duet alignment and background vocals`() {
        val xml = """
            <tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata">
              <body>
                <div>
                  <p begin="00:01.000" end="00:04.200" ttm:agent="v1">
                    <span begin="00:01.000" end="00:01.800">Sitara</span>
                    <span begin="00:01.900" end="00:03.200">light &amp; dark</span>
                    <span ttm:role="x-bg">(shine on)</span>
                  </p>
                  <p begin="00:04.500" end="00:08.000" ttm:agent="v2">
                    <span begin="00:04.500" end="00:06.000">Echoes</span>
                    <span begin="00:06.100" end="00:08.000">return</span>
                  </p>
                  <p begin="00:08.200" end="00:10.000" ttm:role="x-bg">Ooh-oh</p>
                </div>
              </body>
            </tt>
        """.trimIndent()

        val lyrics = TtmlParser.parse(xml, source = "BetterLyrics")
        assertNotNull(lyrics)
        assertTrue(lyrics!!.synced)
        assertEquals("BetterLyrics", lyrics.source)
        assertEquals(3, lyrics.lines.size)

        val first = lyrics.lines[0]
        assertEquals(1_000L, first.startMs)
        assertEquals(4_200L, first.endMs)
        assertEquals("Sitara light & dark", first.text)
        assertEquals(LyricVoice.LEAD, first.voice)
        assertEquals("shine on", first.backgroundText)
        assertEquals(2, first.words.size)
        assertEquals("Sitara", first.words[0].text)
        assertEquals(1_900L, first.words[1].startMs)

        val second = lyrics.lines[1]
        assertEquals(LyricVoice.OPPOSITE, second.voice)
        assertEquals("Echoes return", second.text)

        val third = lyrics.lines[2]
        assertEquals(LyricVoice.BACKGROUND, third.voice)
        assertEquals("Ooh-oh", third.text)
    }

    @Test
    fun `parses hh mm ss and second suffix timestamps and rejects non-ttml`() {
        assertEquals(3_661_500L, TtmlParser.parseTimestampMs("01:01:01.500"))
        assertEquals(12_340L, TtmlParser.parseTimestampMs("12.34s"))
        assertEquals(450L, TtmlParser.parseTimestampMs("450ms"))
        assertNull(TtmlParser.parse("just plain text without paragraphs"))
    }
}
