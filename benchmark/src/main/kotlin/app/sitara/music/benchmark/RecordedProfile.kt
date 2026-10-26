package app.sitara.music.benchmark

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RecordedProfile {
    @get:Rule
    val profile = BaselineProfileRule()

    @Test
    fun criticalJourneys() = profile.collect(
        packageName = PACKAGE,
        maxIterations = 5,
        stableIterations = 3,
        outputFilePrefix = "sitara-recorded",
        // Startup and the rest of the journeys share a baseline, not a startup-only dex layout hint.
        includeInStartupProfile = false,
        filterPredicate = { rule ->
            rule.contains("Lapp/sitara/music/") &&
                !Regex("Lapp/sitara/music/(Benchmark|DemoPlayer|Sample)").containsMatchIn(rule) &&
                !rule.contains("Lapp/sitara/music/source/fake/") &&
                !rule.contains("\$\$ExternalSynthetic") &&
                !rule.contains("\$r8\$")
        },
    ) {
        pressHome()
        startActivityAndWait() // Real MainActivity startup, not a fixture launcher.
        startActivityAndWait(Journeys.intent("home"))
        assertTrue("No Home scrolling observed", Journeys.scroll(device, "home") > 0)
        Journeys.evidence(device, "home")
        requireNotNull(device.wait(Until.findObject(By.desc("Open player")), 5_000)).click()
        Journeys.await(device, "player")
        Journeys.evidence(device, "player")
        device.pressBack()
        Journeys.await(device, "home")
        requireNotNull(device.wait(Until.findObject(By.text("Library")), 5_000)).click()
        assertTrue("No Library scrolling observed", Journeys.scroll(device, "library") > 0)
        Journeys.evidence(device, "library")
        requireNotNull(device.wait(Until.findObject(By.text("Search")), 5_000)).click()
        Journeys.await(device, "search")
        Journeys.evidence(device, "search")
    }
}
