package app.sitara.music.benchmark

import android.content.Intent
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiScrollable
import androidx.test.uiautomator.UiSelector
import androidx.test.uiautomator.Until
import java.io.File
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

    /** UiScrollable reports success after observing Android scroll accessibility events. */
    fun scroll(device: UiDevice, screen: String): Int {
        await(device, screen)
        val list = UiScrollable(UiSelector().resourceId("$screen-content")).setAsVerticalList()
        list.setSwipeDeadZonePercentage(0.2)
        var observed = 0
        repeat(6) {
            if (list.scrollForward(30)) observed++
            device.waitForIdle()
            if (list.scrollBackward(30)) observed++
            device.waitForIdle()
        }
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
