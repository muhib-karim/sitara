package app.sitara.music.benchmark

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import java.io.File
import java.util.regex.Pattern
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

internal const val PACKAGE = "app.sitara.music"

internal object Journeys {
    fun intent(screen: String) = Intent().setClassName(PACKAGE, "$PACKAGE.BenchmarkActivity").putExtra("screen", screen).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    fun await(device: UiDevice, screen: String) {
        val tag = if (screen == "player") "full-player" else "$screen-content"; val appeared = device.wait(Until.hasObject(By.res(tag)), 15_000)
        if (!appeared) { evidence(device, "$screen-missing"); File(requireNotNull(InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null)), "$screen-missing-logcat.txt").writeText(device.executeShellCommand("logcat -d -v brief")) }
        assertTrue("Production $screen destination never appeared", appeared); device.waitForIdle()
    }

    /** Compose suppresses scroll events for UI Automator; verify actual vertical movement of visible anchors. */
    fun scroll(device: UiDevice, screen: String): Int {
        await(device, screen); val instrumentation = InstrumentationRegistry.getInstrumentation(); val samples = JSONArray(); var observed = 0; evidence(device, "$screen-before")
        repeat(12) { index ->
            val bounds = snapshot(device) { requireNotNull(device.findObject(By.res("$screen-content"))).visibleBounds }
            val upper = bounds.top + bounds.height() * 35 / 100; val lower = bounds.top + bounds.height() * 65 / 100; val forward = index % 2 == 0
            val before = anchors(device, screen)
            assertTrue("Gesture injection failed", device.swipe(bounds.centerX(), if (forward) lower else upper, bounds.centerX(), if (forward) upper else lower, 30))
            device.waitForIdle(); val after = anchors(device, screen); val moved = ScrollEvidence.moved(before, after)
            if (moved) observed++; samples.put(JSONObject().put("moved", moved).put("before", JSONObject(before)).put("after", JSONObject(after)))
            if (index == 0) evidence(device, "$screen-scrolled")
        }
        evidence(device, screen); val diagnostics = JSONObject().put("screen", screen).put("movements", samples).toString()
        File(requireNotNull(instrumentation.context.getExternalFilesDir(null)), "$screen-scroll.json").writeText(diagnostics)
        instrumentation.sendStatus(0, Bundle().apply { putString("sitara_scroll_debug", diagnostics) }); return observed
    }

    private fun anchors(device: UiDevice, screen: String): Map<String, List<Int>> = snapshot(device) {
        requireNotNull(device.findObject(By.res("$screen-content"))).findObjects(By.text(Pattern.compile(".+")))
            .mapNotNull { n -> n.visibleBounds.takeIf { it.height() > 0 }?.let { n.text.orEmpty() to it.centerY() } }.filter { it.first.isNotBlank() }.groupBy({ it.first }, { it.second })
    }

    private fun <T> snapshot(device: UiDevice, read: () -> T): T {
        repeat(6) { try { return read() } catch (_: StaleObjectException) { SystemClock.sleep(150); device.waitForIdle() } }
        return read()
    }

    fun evidence(device: UiDevice, screen: String) { val dir = requireNotNull(InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null)); device.takeScreenshot(File(dir, "$screen.png")); device.dumpWindowHierarchy(File(dir, "$screen.xml")) }
    fun publish(screen: String, events: Int, gfxinfo: String) { InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("sitara_scroll", JSONObject().put("screen", screen).put("scroll_movements", events).put("gfxinfo", gfxinfo).toString()) }) }
}

@RunWith(AndroidJUnit4::class)
class RecordedProfile {
    @get:Rule val profile = BaselineProfileRule()

    @Test fun criticalJourneys() = profile.collect(
        packageName = PACKAGE, maxIterations = 5, stableIterations = 3, outputFilePrefix = "sitara-recorded", includeInStartupProfile = false,
        filterPredicate = { r -> r.contains("Lapp/sitara/music/") && !Regex("Lapp/sitara/music/(Benchmark|DemoPlayer|Sample)").containsMatchIn(r) && !r.contains("Lapp/sitara/music/source/fake/") && !r.contains("\$\$ExternalSynthetic") && !r.contains("\$r8\$") },
    ) {
        pressHome(); startActivityAndWait(); startActivityAndWait(Journeys.intent("home"))
        assertTrue("No Home scrolling observed", Journeys.scroll(device, "home") > 0); Journeys.evidence(device, "home")
        device.findObject(UiSelector().description("Open player")).click(); Journeys.await(device, "player"); Journeys.evidence(device, "player"); device.pressBack(); Journeys.await(device, "home")
        device.findObject(UiSelector().text("Library")).click(); assertTrue("No Library scrolling observed", Journeys.scroll(device, "library") > 0); Journeys.evidence(device, "library")
        device.findObject(UiSelector().text("Search")).click(); Journeys.await(device, "search"); Journeys.evidence(device, "search")
    }
}

@RunWith(AndroidJUnit4::class)
class ScrollJourney {
    @Test fun measure() {
        val device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()); val screen = requireNotNull(InstrumentationRegistry.getArguments().getString("screen")); require(screen == "home" || screen == "library")
        val launch = device.executeShellCommand("am start -W -n $PACKAGE/.BenchmarkActivity --es screen $screen -f 0x10008000")
        assertTrue("Fixture activity did not launch: $launch", launch.lineSequence().any { it.trim() == "Status: ok" }); Journeys.await(device, screen)
        device.executeShellCommand("dumpsys gfxinfo $PACKAGE reset"); val events = Journeys.scroll(device, screen); val frames = device.executeShellCommand("dumpsys gfxinfo $PACKAGE")
        Journeys.evidence(device, screen); Journeys.publish(screen, events, frames)
    }
}
