package app.sitara.music

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Every module's English strings have a Bangla counterpart with the same format arguments and plural keys, and no
 * screen draws an English literal with Text("…") outside the resources (the brand mark and a URL hint excepted).
 */
class TranslationsTest {
    private val root = File("..").canonicalFile
    private val modules = listOf("app", "core/designsystem", "core/player", "feature/home", "feature/library", "feature/player", "feature/search", "feature/settings")

    private class Entry(val args: List<String>, val quantities: Set<String>)

    private fun read(file: File): Map<String, Entry> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val entries = mutableMapOf<String, Entry>()
        val strings = doc.getElementsByTagName("string")
        for (i in 0 until strings.length) {
            val e = strings.item(i) as Element
            entries[e.getAttribute("name")] = Entry(args(e.textContent), emptySet())
        }
        val plurals = doc.getElementsByTagName("plurals")
        for (i in 0 until plurals.length) {
            val e = plurals.item(i) as Element
            val items = e.getElementsByTagName("item")
            val quantities = (0 until items.length).map { (items.item(it) as Element).getAttribute("quantity") }.toSet()
            val other = (0 until items.length).map { items.item(it) as Element }.first { it.getAttribute("quantity") == "other" }
            entries[e.getAttribute("name")] = Entry(args(other.textContent), quantities)
        }
        return entries
    }

    private fun args(text: String) = Regex("%(\\d+\\$)?[sdf]").findAll(text).map { it.value }.toList().sorted()

    @Test
    fun `every English string has a Bangla one with the same arguments`() {
        var total = 0
        for (module in modules) {
            val english = read(root.resolve("$module/src/main/res/values/strings.xml"))
            val bangla = read(root.resolve("$module/src/main/res/values-bn/strings.xml"))
            assertEquals("$module: keys", english.keys.sorted(), bangla.keys.sorted())
            for ((key, entry) in english) {
                val translated = bangla.getValue(key)
                assertEquals("$module $key: format arguments", entry.args, translated.args)
                if (entry.quantities.isNotEmpty()) assertTrue("$module $key: plural needs other", "other" in translated.quantities)
            }
            total += english.size
        }
        assertTrue("strings were found ($total)", total > 500)
    }

    // Text("…") alone let English through in content descriptions, icon labels, custom actions and model labels.
    @Test
    fun `screens draw no English literal outside the resources`() {
        val allowed = setOf("Text(\"Sitara\"", "Text(\"music.youtube.com/playlist?list=…\")")
        val word = "\"[A-Za-z][^\"]*\""
        val literals = listOf(
            Regex("""Text\(\s*(text\s*=\s*)?$word"""),
            Regex("""(contentDescription|stateDescription|onClickLabel|onLongClickLabel)\s*=\s*$word"""),
            Regex("""\bIcon\([^,()]+,\s*$word"""),
            Regex("""CustomAccessibilityAction\(\s*$word"""),
        )
        val found = (modules.filter { it != "core/player" } + listOf("core/model", "core/common")).flatMap { module ->
            root.resolve("$module/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
                file.readLines().mapIndexedNotNull { index, line ->
                    literals.firstNotNullOfOrNull { it.find(line)?.value }?.takeIf { allowed.none { line.contains(it) } }?.let { "${file.name}:${index + 1} $it" }
                }
            }.toList()
        }
        assertTrue("Hard-coded text:\n" + found.joinToString("\n"), found.isEmpty())
    }

    @Test
    fun `words shown from the model come from the screens, not from English in the model`() {
        // Names and counts On this phone, the artist share sheet and listening time used to carry English from here.
        val model = root.resolve("core/model/src/main/kotlin/app/sitara/music/core/model")
        val leaks = listOf("\"Various artists\"", " songs\"", "\"1 song\"", "ShareTarget(name, \"Artist\"")
        val found = model.walkTopDown().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line -> leaks.firstOrNull { line.contains(it) }?.let { "${file.name}:${index + 1} $it" } }
        }.toList()
        assertTrue("English in the model:\n" + found.joinToString("\n"), found.isEmpty())
        val common = root.resolve("core/common/src/main/kotlin/app/sitara/music/core/common/Outcome.kt").readText()
        assertTrue("listening time is worded by the screens", "\" min\"" !in common && "min\"" !in common)
    }
}
