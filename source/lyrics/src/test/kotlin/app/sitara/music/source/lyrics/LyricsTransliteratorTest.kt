package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LyricsTransliteratorTest {
    @Test
    fun `detects supported scripts and ignores pure Latin or empty lines`() {
        assertFalse(LyricsTransliterator.hasTransliterableScript(""))
        assertFalse(LyricsTransliterator.hasTransliterableScript("   "))
        assertFalse(LyricsTransliterator.hasTransliterableScript("Hello, world! 2026"))
        assertNull(LyricsTransliterator.transliterateLine(""))
        assertNull(LyricsTransliterator.transliterateLine("Shine on, Sitara!"))

        assertTrue(LyricsTransliterator.hasTransliterableScript("সিতারা"))
        assertTrue(LyricsTransliterator.hasTransliterableScript("सितारा"))
        assertTrue(LyricsTransliterator.hasTransliterableScript("ستارہ"))
        assertTrue(LyricsTransliterator.hasTransliterableScript("さくら"))
        assertTrue(LyricsTransliterator.hasTransliterableScript("コーヒー"))
        assertTrue(LyricsTransliterator.hasTransliterableScript("사랑해"))
        assertTrue(LyricsTransliterator.hasTransliterableScript("Привет"))
    }

    @Test
    fun `transliterates Bangla with inherent vowel, hasanta, nukta, chandrabindu, khanda ta and conjuncts`() {
        assertEquals(
            "amar sonar bangla, ami tomay bhalobasi",
            LyricsTransliterator.transliterateLine("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি"),
        )
        assertEquals("sitara", LyricsTransliterator.transliterateLine("সিতারা"))
        assertEquals("swopno", LyricsTransliterator.transliterateLine("স্বপ্ন"))
        assertEquals("koshto", LyricsTransliterator.transliterateLine("কষ্ট"))
        assertEquals("hothat", LyricsTransliterator.transliterateLine("হঠাৎ"))
        assertEquals("chand", LyricsTransliterator.transliterateLine("চাঁদ"))
        assertEquals("rong", LyricsTransliterator.transliterateLine("রং"))
        assertEquals("duhkho", LyricsTransliterator.transliterateLine("দুঃখ"))
        assertEquals("hridoy", LyricsTransliterator.transliterateLine("হৃদয়"))
        assertEquals("pari", LyricsTransliterator.transliterateLine("পাড়ি"))
        assertEquals("pari", LyricsTransliterator.transliterateLine("পাড\u09BCি")) // decomposed ড + nukta
        assertEquals("asharh", LyricsTransliterator.transliterateLine("আষাঢ়"))
        assertEquals("shyam", LyricsTransliterator.transliterateLine("শ্যাম"))
        assertEquals("khoma", LyricsTransliterator.transliterateLine("ক্ষমা"))
        assertEquals("okkhor", LyricsTransliterator.transliterateLine("অক্ষর"))
        assertEquals("gyan", LyricsTransliterator.transliterateLine("জ্ঞান"))
    }

    @Test
    fun `transliterates Hindi Devanagari with schwa deletion, halant, anusvara and nukta consonants`() {
        assertEquals("tum hi ho", LyricsTransliterator.transliterateLine("तुम ही हो"))
        assertEquals("sitara", LyricsTransliterator.transliterateLine("सितारा"))
        assertEquals("namaste", LyricsTransliterator.transliterateLine("नमस्ते"))
        assertEquals("sapna", LyricsTransliterator.transliterateLine("सपना"))
        assertEquals("dharkan", LyricsTransliterator.transliterateLine("धड़कन"))
        assertEquals("chand", LyricsTransliterator.transliterateLine("चाँद"))
        assertEquals("rang", LyricsTransliterator.transliterateLine("रंग"))
        assertEquals("sambhav", LyricsTransliterator.transliterateLine("संभव"))
        assertEquals("pyar", LyricsTransliterator.transliterateLine("प्यार"))
        assertEquals("gyan", LyricsTransliterator.transliterateLine("ज्ञान"))

        // Nukta consonants (both precomposed and base + combining nukta U+093C).
        assertEquals("qayamat", LyricsTransliterator.transliterateLine("क़यामत"))
        assertEquals("khabar", LyricsTransliterator.transliterateLine("ख़बर"))
        assertEquals("ghazal", LyricsTransliterator.transliterateLine("ग़ज़ल"))
        assertEquals("zindagi", LyricsTransliterator.transliterateLine("ज़िंदगी"))
        assertEquals("bara", LyricsTransliterator.transliterateLine("बड़ा"))
        assertEquals("parhna", LyricsTransliterator.transliterateLine("पढ़ना"))
        assertEquals("fiza", LyricsTransliterator.transliterateLine("फ़िज़ा"))
        assertEquals("qa", LyricsTransliterator.transliterateLine("\u0958"))
        assertEquals("fa", LyricsTransliterator.transliterateLine("\u095E"))
    }

    @Test
    fun `transliterates Urdu and Perso-Arabic including Urdu letters and harakat`() {
        assertEquals("salam", LyricsTransliterator.transliterateLine("سلام"))
        assertEquals("chand", LyricsTransliterator.transliterateLine("چاند"))
        assertEquals("ghar", LyricsTransliterator.transliterateLine("گھر"))
        assertEquals("pyar", LyricsTransliterator.transliterateLine("پیار"))
        assertEquals("aawaz", LyricsTransliterator.transliterateLine("آواز"))
        assertEquals("hawa", LyricsTransliterator.transliterateLine("ہوا"))
        assertEquals("kahan", LyricsTransliterator.transliterateLine("کہاں"))
        assertEquals("sitara", LyricsTransliterator.transliterateLine("سِتارہ"))
        assertEquals("muhabbat", LyricsTransliterator.transliterateLine("مُحَبَّت"))
        assertEquals("urdu", LyricsTransliterator.transliterateLine("اُردُو"))
        assertEquals("urdo", LyricsTransliterator.transliterateLine("اُردو"))
        assertEquals("mere", LyricsTransliterator.transliterateLine("مےرے"))

        // Urdu-specific consonants: پ ٹ چ ڈ ڑ ژ گ ں ے
        val urduLetters = LyricsTransliterator.transliterateLine("پ ٹ چ ڈ ڑ ژ گ ں ے")
        assertEquals("p t ch d r zh g n e", urduLetters)
    }

    @Test
    fun `transliterates Japanese Hiragana and Katakana to Hepburn Romaji with digraphs, sokuon and choonpu`() {
        assertEquals("sakura", LyricsTransliterator.transliterateLine("さくら"))
        assertEquals("arigatou", LyricsTransliterator.transliterateLine("ありがとう"))
        assertEquals("kyaku", LyricsTransliterator.transliterateLine("きゃく"))
        assertEquals("shourai", LyricsTransliterator.transliterateLine("しょうらい"))
        assertEquals("zutto", LyricsTransliterator.transliterateLine("ずっと"))
        assertEquals("matcha", LyricsTransliterator.transliterateLine("まっちゃ"))
        assertEquals("shin'ya", LyricsTransliterator.transliterateLine("しんや"))
        assertEquals("ren'ai", LyricsTransliterator.transliterateLine("れんあい"))

        // Katakana with prolonged sound mark, loanword digraphs, and middle dot.
        assertEquals("koohii", LyricsTransliterator.transliterateLine("コーヒー"))
        assertEquals("merodii", LyricsTransliterator.transliterateLine("メロディー"))
        assertEquals("kafe", LyricsTransliterator.transliterateLine("カフェ"))
        assertEquals("sutaa", LyricsTransliterator.transliterateLine("スター"))
        assertEquals("rokku rooru", LyricsTransliterator.transliterateLine("ロック・ロール"))
    }

    @Test
    fun `transliterates Korean Hangul syllables via algorithmic Unicode decomposition`() {
        assertEquals("saranghae", LyricsTransliterator.transliterateLine("사랑해"))
        assertEquals("annyeonghaseyo", LyricsTransliterator.transliterateLine("안녕하세요"))
        assertEquals("seoul", LyricsTransliterator.transliterateLine("서울"))
        assertEquals("hanguk", LyricsTransliterator.transliterateLine("한국"))
        assertEquals("hangugeo", LyricsTransliterator.transliterateLine("한국어"))
        assertEquals("gamsahamnida", LyricsTransliterator.transliterateLine("감사합니다"))
        assertEquals("byeolbit", LyricsTransliterator.transliterateLine("별빛"))
        assertEquals("isseo", LyricsTransliterator.transliterateLine("있어"))
        assertEquals("molla", LyricsTransliterator.transliterateLine("몰라"))
        assertEquals("kkk", LyricsTransliterator.transliterateLine("ㅋㅋㅋ"))
    }

    @Test
    fun `transliterates Cyrillic while preserving case and punctuation`() {
        assertEquals("Privet, mir!", LyricsTransliterator.transliterateLine("Привет, мир!"))
        assertEquals("MOSKVA", LyricsTransliterator.transliterateLine("МОСКВА"))
        assertEquals("Lyubov i muzyka", LyricsTransliterator.transliterateLine("Любовь и музыка"))
        assertEquals("Shou nachinayetsya", LyricsTransliterator.transliterateLine("Шоу начинается"))
        assertEquals("Schastye", LyricsTransliterator.transliterateLine("Счастье"))
        assertEquals("Yeshchyo raz", LyricsTransliterator.transliterateLine("Ещё раз"))
        assertEquals("SHOU", LyricsTransliterator.transliterateLine("ШОУ"))
    }

    @Test
    fun `preserves mixed Latin words, spaces, numbers and punctuation`() {
        assertEquals(
            "Baby amar mon! (2026)",
            LyricsTransliterator.transliterateLine("Baby আমার mon! (2026)"),
        )
        assertEquals(
            "Sitara · sitara — sitara",
            LyricsTransliterator.transliterateLine("Sitara · সিতারা — سِتارہ"),
        )
        assertEquals(
            "zutto love you, saranghae!",
            LyricsTransliterator.transliterateLine("ずっと love you, 사랑해!"),
        )
    }

    @Test
    fun `transliterates whole Lyrics object line by line preserving nulls for Latin and blank lines`() {
        val lyrics = Lyrics(
            lines = listOf(
                LyricsLine(0L, 2_000L, "Hello sunshine"),
                LyricsLine(2_000L, 4_000L, ""),
                LyricsLine(4_000L, 6_000L, "আমার সোনার বাংলা"),
                LyricsLine(6_000L, 8_000L, "तुम ही हो"),
                LyricsLine(8_000L, 10_000L, "사랑해 forever"),
            ),
            synced = true,
            source = "test",
        )

        val result = LyricsTransliterator.transliterate(lyrics)

        assertEquals(
            listOf(
                null,
                null,
                "amar sonar bangla",
                "tum hi ho",
                "saranghae forever",
            ),
            result,
        )
        assertEquals(emptyList<String?>(), LyricsTransliterator.transliterate(Lyrics.Empty))
    }
}
