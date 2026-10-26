package app.sitara.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.XmlResourceParser
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LauncherShortcutsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `each shortcut action maps to its target`() {
        assertEquals(ShortcutTarget.SEARCH, shortcutTarget(SHORTCUT_ACTION_SEARCH))
        assertEquals(ShortcutTarget.LIKED_SONGS, shortcutTarget(SHORTCUT_ACTION_LIKED))
        assertEquals(ShortcutTarget.NOW_PLAYING, shortcutTarget(SHORTCUT_ACTION_NOW_PLAYING))
    }

    @Test
    fun `a plain launcher tap and unknown actions go nowhere special`() {
        assertNull(shortcutTarget(null))
        assertNull(shortcutTarget(Intent.ACTION_MAIN))
        assertNull(shortcutTarget("app.sitara.music.action.UNKNOWN"))
        assertNull(shortcutTarget(""))
    }

    @Test
    fun `the activity declares the shortcuts resource`() {
        val info = context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            PackageManager.GET_META_DATA,
        )
        assertEquals(R.xml.shortcuts, info.metaData.getInt("android.app.shortcuts"))
        // singleTask delivers a shortcut while Sitara is open through onNewIntent instead of a second activity.
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode)
        assertTrue(info.exported)
    }

    @Test
    fun `the three static shortcuts are complete and explicit`() {
        val shortcuts = readShortcuts()
        assertEquals(3, shortcuts.size)
        assertEquals(3, shortcuts.map { it.id }.distinct().size)
        assertEquals(
            setOf(SHORTCUT_ACTION_SEARCH, SHORTCUT_ACTION_LIKED, SHORTCUT_ACTION_NOW_PLAYING),
            shortcuts.map { it.action }.toSet(),
        )
        shortcuts.forEach { shortcut ->
            assertTrue("${shortcut.id} is enabled", shortcut.enabled)
            assertTrue("${shortcut.id} has a short label", context.getString(shortcut.shortLabel).isNotBlank())
            assertTrue("${shortcut.id} has a long label", context.getString(shortcut.longLabel).isNotBlank())
            assertNotNull("${shortcut.id} has an icon", context.getDrawable(shortcut.icon))
            assertEquals(context.packageName, shortcut.targetPackage)
            assertEquals(MainActivity::class.java.name, shortcut.targetClass)
            assertNotNull(
                "${shortcut.id} opens MainActivity",
                context.packageManager.getActivityInfo(
                    ComponentName(shortcut.targetPackage, shortcut.targetClass),
                    PackageManager.GET_META_DATA,
                ),
            )
        }
    }

    @Test
    fun `the adaptive icon ships a monochrome layer`() {
        val layers = childTags(R.mipmap.ic_launcher)
        assertTrue("background", layers.contains("background"))
        assertTrue("foreground", layers.contains("foreground"))
        assertTrue("monochrome", layers.contains("monochrome"))

        val monochrome = readVector(R.drawable.ic_launcher_monochrome)
        assertEquals(108f, monochrome.width)
        assertEquals(108f, monochrome.height)
        assertTrue("has at least one shape", monochrome.fills.isNotEmpty())
        assertTrue("is a single-colour mask", monochrome.fills.all { it.equals("#FFFFFFFF", ignoreCase = true) })
        // Android masks the monochrome layer with the themed-icon shape; art outside the safe zone would be clipped.
        assertTrue(
            "art stays inside the 72dp safe zone",
            monochrome.points.all { (x, y) -> x in 18f..90f && y in 18f..90f },
        )
    }

    private data class Shortcut(
        val id: String,
        val enabled: Boolean,
        val icon: Int,
        val shortLabel: Int,
        val longLabel: Int,
        val action: String,
        val targetPackage: String,
        val targetClass: String,
    )

    private fun readShortcuts(): List<Shortcut> {
        val parser = context.resources.getXml(R.xml.shortcuts)
        val shortcuts = mutableListOf<Shortcut>()
        var current: Shortcut? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "shortcut" -> {
                        current = Shortcut(
                            id = parser.attr("shortcutId").orEmpty(),
                            enabled = parser.getAttributeBooleanValue(ANDROID, "enabled", true),
                            icon = parser.getAttributeResourceValue(ANDROID, "icon", 0),
                            shortLabel = parser.getAttributeResourceValue(ANDROID, "shortcutShortLabel", 0),
                            longLabel = parser.getAttributeResourceValue(ANDROID, "shortcutLongLabel", 0),
                            action = "",
                            targetPackage = "",
                            targetClass = "",
                        )
                    }
                    "intent" -> {
                        val shortcut = current ?: continue
                        current = shortcut.copy(
                            action = parser.attr("action").orEmpty(),
                            targetPackage = parser.attr("targetPackage").orEmpty(),
                            targetClass = parser.attr("targetClass").orEmpty(),
                        )
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "shortcut") {
                    current?.let(shortcuts::add)
                    current = null
                }
            }
        }
        return shortcuts
    }

    private fun childTags(res: Int): Set<String> {
        val parser = context.resources.getXml(res)
        val tags = mutableSetOf<String>()
        var depth = 0
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> {
                    if (depth == 1) tags += parser.name
                    depth++
                }
                XmlPullParser.END_TAG -> depth--
            }
        }
        return tags
    }

    private class Vector(val width: Float, val height: Float, val fills: List<String>, val points: List<Pair<Float, Float>>)

    private fun readVector(res: Int): Vector {
        val parser = context.resources.getXml(res)
        var width = 0f
        var height = 0f
        val fills = mutableListOf<String>()
        val points = mutableListOf<Pair<Float, Float>>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) {
                "vector" -> {
                    width = parser.dimension("width")
                    height = parser.dimension("height")
                }
                "path" -> {
                    parser.attr("fillColor")?.let(fills::add)
                    parser.attr("pathData")
                        ?.let { path -> NUMBER.findAll(path).map { it.value.toFloat() }.toList() }
                        ?.chunked(2)
                        ?.filter { it.size == 2 }
                        ?.forEach { (x, y) -> points += x to y }
                }
            }
        }
        return Vector(width, height, fills, points)
    }

    private fun XmlPullParser.attr(name: String): String? =
        getAttributeValue(ANDROID, name) ?: getAttributeValue(null, name)

    private fun XmlPullParser.dimension(name: String): Float =
        attr(name)?.let { NUMBER.find(it)?.value?.toFloat() } ?: 0f

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
        val NUMBER = Regex("""-?\d+(\.\d+)?""")
    }
}
