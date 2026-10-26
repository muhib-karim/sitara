package app.sitara.music.benchmark

import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import java.io.File
import java.util.concurrent.TimeoutException
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue

internal const val PACKAGE = "app.sitara.music"

internal object Journeys {
    fun intent(screen: String) = Intent().setClassName(PACKAGE, "$PACKAGE.BenchmarkActivity")
        .putExtra("screen", screen)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    fun await(device: UiDevice, screen: String) {
        val tag = if (screen == "player") "full-player" else "$screen-content"
        assertTrue("Production $screen destination never appeared", device.wait(Until.hasObject(By.res(tag)), 15_000))
        device.waitForIdle()
    }

    /** Count actual vertical events from the destination, not UiScrollable's can-scroll-further flag. */
    fun scroll(device: UiDevice, screen: String): Int {
        await(device, screen)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val samples = JSONArray()
        var observed = 0
        evidence(device, "$screen-before")
        repeat(12) { index ->
            val bounds = requireNotNull(device.findObject(By.res("$screen-content"))).visibleBounds
            val upper = bounds.top + bounds.height() / 4
            val lower = bounds.bottom - bounds.height() / 4
            val forward = index % 2 == 0
            try {
                val event = instrumentation.uiAutomation.executeAndWaitForEvent(
                    { device.swipe(bounds.centerX(), if (forward) lower else upper, bounds.centerX(), if (forward) upper else lower, 30) },
                    { event ->
                        event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED &&
                            event.packageName?.toString() == PACKAGE &&
                            event.source?.viewIdResourceName == "$screen-content" &&
                            (event.scrollDeltaY != 0 || (event.scrollY > 0 && event.maxScrollY > 0))
                    },
                    2_000,
                )
                samples.put(JSONObject().put("source", "$screen-content").put("y", event.scrollY).put("delta_y", event.scrollDeltaY).put("max_y", event.maxScrollY))
                observed++
                event.recycle()
            } catch (_: TimeoutException) {
                samples.put(JSONObject().put("unobserved", index))
            }
            device.waitForIdle()
        }
        evidence(device, screen)
        val diagnostics = JSONObject().put("screen", screen).put("events", samples).toString()
        File(requireNotNull(instrumentation.context.getExternalFilesDir(null)), "$screen-scroll.json").writeText(diagnostics)
        instrumentation.sendStatus(0, Bundle().apply { putString("sitara_scroll_debug", diagnostics) })
        return observed
    }

    fun evidence(device: UiDevice, screen: String) {
        val directory = requireNotNull(InstrumentationRegistry.getInstrumentation().context.getExternalFilesDir(null))
        device.takeScreenshot(File(directory, "$screen.png"))
        device.dumpWindowHierarchy(File(directory, "$screen.xml"))
    }

    fun publish(screen: String, events: Int, gfxinfo: String) {
        val payload = JSONObject().put("screen", screen).put("scroll_events", events).put("gfxinfo", gfxinfo)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("sitara_scroll", payload.toString()) })
    }
}
