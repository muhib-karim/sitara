package app.sitara.music.benchmark

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Driven independently for Home and Library by perf_gate.py; no Macrobenchmark timing suppression. */
@RunWith(AndroidJUnit4::class)
class ScrollJourney {
    @Test
    fun measure() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val device = UiDevice.getInstance(instrumentation)
        val screen = requireNotNull(InstrumentationRegistry.getArguments().getString("screen"))
        require(screen == "home" || screen == "library")
        // A self-instrumenting driver is backgrounded; launch as the shell like Macrobenchmark.
        val launch = device.executeShellCommand("am start -W -n $PACKAGE/.BenchmarkActivity --es screen $screen -f 0x10008000")
        assertTrue("Fixture activity did not launch: $launch", launch.lineSequence().any { it.trim() == "Status: ok" })
        Journeys.await(device, screen)
        device.executeShellCommand("dumpsys gfxinfo $PACKAGE reset")
        val events = Journeys.scroll(device, screen)
        val frames = device.executeShellCommand("dumpsys gfxinfo $PACKAGE")
        Journeys.evidence(device, screen)
        Journeys.publish(screen, events, frames)
    }
}
