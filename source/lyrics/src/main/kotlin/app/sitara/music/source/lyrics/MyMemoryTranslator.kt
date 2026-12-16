package app.sitara.music.source.lyrics

import app.sitara.music.core.model.LyricsTranslation
import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.text.BreakIterator
import java.util.Locale
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

private const val MAX_QUERY_BYTES = 500
enum class TranslationProblem { OFFLINE, DAILY_LIMIT, SAME_LANGUAGE, SERVICE }
class TranslationException(val problem: TranslationProblem, message: String, cause: Throwable? = null) : IOException(message, cause)
interface TranslationCache { suspend fun get(trackId: String, providerId: String, language: String): LyricsTranslation?; suspend fun put(trackId: String, providerId: String, translation: LyricsTranslation) }
fun myMemoryTranslator(cache: TranslationCache): MyMemoryTranslator = MyMemoryTranslator(lyricsHttpClient(20), cache)

class MyMemoryTranslator(private val client: OkHttpClient, private val cache: TranslationCache, private val baseUrl: HttpUrl = "https://api.mymemory.translated.net/".toHttpUrl()) {
    suspend fun translate(trackId: String, providerId: String, lines: List<String>, language: String): LyricsTranslation {
        cache.get(trackId, providerId, language)?.let { return it }
        val pieces = lines.map { it.trim() }.filter { it.isNotEmpty() }.distinct().associateWith(::translationParts)
        val translated = mutableMapOf<String, String>(); var detected: String? = null; var same = 0
        val chunks = chunked(pieces.values.flatten().map { it.text }.distinct())
        for (chunk in chunks) {
            val answer = ask(chunk.joinToString("\n"), language) ?: run { same++; continue }
            detected = detected ?: answer.detected; val parts = answer.text.split("\n")
            if (parts.size == chunk.size) {
                chunk.zip(parts).forEach { (l, p) -> translated[l] = p.trim() }
            } else {
                chunk.forEach { l -> translated[l] = ask(l, language)?.text?.replace('\n', ' ')?.trim().orEmpty() }
            }
        }
        if (chunks.isNotEmpty() && same == chunks.size) throw TranslationException(TranslationProblem.SAME_LANGUAGE, "The lyrics are already in $language")
        val translation = LyricsTranslation(lines.map { line -> val p = pieces[line.trim()].orEmpty(); if (p.none { it.text in translated }) "" else p.joinToString("") { (translated[it.text] ?: it.text) + it.after } }, detected, language)
        cache.put(trackId, providerId, translation); return translation
    }

    private class Answer(val text: String, val detected: String?)
    private suspend fun ask(text: String, language: String): Answer? {
        val url = baseUrl.newBuilder().addPathSegment("get").addQueryParameter("q", text).addQueryParameter("langpair", "autodetect|$language").build()
        val (code, body) = try { client.httpGet(url) } catch (e: UnknownHostException) { throw TranslationException(TranslationProblem.OFFLINE, "No connection to MyMemory", e) } catch (e: ConnectException) { throw TranslationException(TranslationProblem.OFFLINE, "No connection to MyMemory", e) }
        if (code == 429) throw TranslationException(TranslationProblem.DAILY_LIMIT, "MyMemory's free daily limit is used up")
        if (code !in 200..299) throw TranslationException(TranslationProblem.SERVICE, "MyMemory answered $code")
        val json = try { body.parseJsonObject("MyMemory") } catch (e: IOException) { throw TranslationException(TranslationProblem.SERVICE, "MyMemory sent an answer that is not JSON", e) }
        val status = json.get("responseStatus")?.toString()?.toDoubleOrNull()?.toInt(); val data = json.getObject("responseData"); val translated = data.getString("translatedText").orEmpty()
        return when {
            json.getBoolean("quotaFinished") || status == 429 || translated.startsWith("MYMEMORY WARNING") -> throw TranslationException(TranslationProblem.DAILY_LIMIT, "MyMemory's free daily limit is used up")
            status == 403 && "DISTINCT LANGUAGES" in translated.uppercase() -> null
            status != 200 -> throw TranslationException(TranslationProblem.SERVICE, "MyMemory refused: ${json.getString("responseDetails").orEmpty()}")
            else -> Answer(translated, data.getString("detectedLanguage")?.substringBefore('-')?.lowercase())
        }
    }
}

private fun chunked(lines: List<String>): List<List<String>> {
    val chunks = mutableListOf<MutableList<String>>(); var bytes = 0
    for (line in lines) { val sz = line.toByteArray().size; val cur = chunks.lastOrNull(); if (cur == null || bytes + 1 + sz > MAX_QUERY_BYTES) { chunks += mutableListOf(line); bytes = sz } else { cur += line; bytes += 1 + sz } }
    return chunks
}
private data class TranslationPart(val text: String, val after: String)
private fun translationParts(line: String): List<TranslationPart> {
    val b = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(line) }; val parts = mutableListOf<TranslationPart>(); var start = 0
    while (start < line.length) {
        var end = start; var wordEnd = start; var bytes = 0; var next = b.following(start)
        while (next != BreakIterator.DONE) { val sz = line.substring(end, next).toByteArray(Charsets.UTF_8).size; if (bytes + sz > MAX_QUERY_BYTES) break; bytes += sz; end = next; if (line[end - 1].isWhitespace()) wordEnd = end; next = b.next() }
        if (end == start) throw TranslationException(TranslationProblem.SERVICE, "A text cluster exceeds the translation limit")
        if (end < line.length && wordEnd > start) end = wordEnd; val frag = line.substring(start, end); val text = frag.trimEnd(); if (text.isNotEmpty()) parts += TranslationPart(text, frag.substring(text.length)); start = end
    }
    return parts
}
