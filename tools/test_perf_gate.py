import unittest
from unittest.mock import patch
import json
import tempfile
from pathlib import Path

import perf_gate

from perf_gate import MIN_FRAMES, check, frame_percentile_ms, janky_percent, total_frames, total_time_ms


ENVIRONMENT = {
    "api": "34", "device": "pixel_6", "fingerprint": "api34-image", "abi": "x86_64",
    "size": "Physical size: 1080x2400", "density": "Physical density: 420", "airplane_mode": "1",
    "renderer": "swiftshader_indirect", "variant": "benchmark-minified",
}


def calibrated_limits(cold=3000, home=150, library=150):
    return {
        "cold_start_ms": cold, "home_frame_p90_ms": home, "library_frame_p90_ms": library,
        "calibration": {
            "run_ids": ["1", "2", "3"], "revision": "calibration-head", "environment": dict(ENVIRONMENT),
            "samples": {"cold_start_ms": [2000] * 3, "home_frame_p90_ms": [90] * 3, "library_frame_p90_ms": [90] * 3},
        },
    }


class PerfGateTest(unittest.TestCase):
    def test_reads_total_time_from_am_start(self):
        out = "Starting: Intent { cmp=app.sitara.music/.MainActivity }\nStatus: ok\nLaunchState: COLD\nTotalTime: 1834\nWaitTime: 1840\n"
        self.assertEqual(1834, total_time_ms(out))
        self.assertIsNone(total_time_ms("Error: Activity not started"))

    def test_reads_janky_share_from_gfxinfo(self):
        out = "Total frames rendered: 412\nJanky frames: 37 (8.98%)\n50th percentile: 9ms\n"
        self.assertEqual(8.98, janky_percent(out))
        self.assertIsNone(janky_percent("No process found"))

    def test_reads_frame_percentiles_from_gfxinfo(self):
        out = "Janky frames: 412 (100.00%)\n50th percentile: 57ms\n90th percentile: 89ms\n95th percentile: 101ms\n"
        self.assertEqual(57, frame_percentile_ms(out, 50))
        self.assertEqual(89, frame_percentile_ms(out, 90))
        self.assertIsNone(frame_percentile_ms("nothing", 90))

    @staticmethod
    def valid_result():
        return {
            "cold_start_ms": 2500, "cold_starts": [2500] * 5, "environment": dict(ENVIRONMENT), "revision": "current-head",
            "scrolls": {screen: {"screen": screen, "frame_p90_ms": 90, "frames": 120, "scroll_movements": 12}
                        for screen in ("home", "library")},
        }

    def test_rejects_warm_or_failed_launches(self):
        self.assertIsNone(total_time_ms("Status: ok\nLaunchState: WARM\nTotalTime: 50"))
        self.assertIsNone(total_time_ms("Status: timeout\nLaunchState: COLD\nTotalTime: 50"))

    def test_requires_five_finite_cold_starts_and_both_scrolling_journeys(self):
        limits = calibrated_limits()
        self.assertEqual([], check(self.valid_result(), limits))
        for value in (float("nan"), float("inf"), -1, None):
            result = self.valid_result()
            result["cold_start_ms"] = value
            self.assertTrue(check(result, limits))
        for key in ("home", "library"):
            result = self.valid_result()
            del result["scrolls"][key]
            self.assertTrue(check(result, limits))
        result = self.valid_result()
        result["cold_starts"] = [2500]
        self.assertTrue(check(result, limits))

    def test_rejects_wrong_screen_empty_scrolls_and_regressions(self):
        limits = calibrated_limits()
        for field, value in (("screen", "error"), ("frames", 0), ("scroll_movements", 0), ("frame_p90_ms", 200), ("frame_p90_ms", float("nan"))):
            result = self.valid_result()
            result["scrolls"]["library"][field] = value
            self.assertTrue(check(result, limits), (field, value))
        result = self.valid_result()
        result["cold_starts"] = [3100] * 5
        result["cold_start_ms"] = 3100
        self.assertTrue(check(result, limits))

    def test_reads_total_frames_from_gfxinfo(self):
        self.assertEqual(412, total_frames("Total frames rendered: 412\nJanky frames: 37 (8.98%)\n"))
        self.assertIsNone(total_frames("No process found"))

    def test_a_scroll_pass_with_no_frames_is_unmeasured_not_a_pass_or_a_5s_frame(self):
        # What dumpsys gfxinfo printed on CI when the emulator drew nothing (run 40235435030):
        empty = "Total frames rendered: 0\nJanky frames: 0 (0.00%)\n50th percentile: 4950ms\n90th percentile: 4950ms\n"
        self.assertEqual(0, total_frames(empty))
        self.assertEqual(4950, frame_percentile_ms(empty, 90))  # the top bucket, not a real frame time
        result = self.valid_result()
        result["scrolls"]["home"].update(frames=0, frame_p90_ms=None)
        limits = calibrated_limits(3500, 250, 250)
        self.assertEqual(["home: insufficient frames", "home: frame time not measured"], check(result, limits))

    def test_a_real_slow_frame_time_still_fails(self):
        result = self.valid_result()
        result["scrolls"]["home"]["frame_p90_ms"] = 400
        limits = calibrated_limits(3500, 250, 250)
        self.assertEqual(["home: frame time 400 is over 250"], check(result, limits))


class RecordedJourneysTest(unittest.TestCase):
    def test_scroll_result_requires_instrumentation_completion_and_valid_payload(self):
        payload = {"screen": "library", "scroll_movements": 4, "gfxinfo": "Total frames rendered: 60\n90th percentile: 70ms"}
        output = "INSTRUMENTATION_STATUS: sitara_scroll=" + json.dumps(payload) + "\nOK (1 test)\n"
        self.assertEqual(payload, perf_gate.scroll_payload(output))
        for invalid in (output.replace("OK (1 test)", "FAILURES!!!"), "OK (1 test)", "INSTRUMENTATION_STATUS: sitara_scroll={}\nOK (1 test)"):
            self.assertIsNone(perf_gate.scroll_payload(invalid))

    def test_collector_retries_zero_frames_and_records_independent_destinations(self):
        cold = "Status: ok\nLaunchState: COLD\nTotalTime: 1000"
        counts = {"home": 0, "library": 0}
        def shell(*args):
            if args[:2] == ("am", "instrument"):
                screen = args[args.index("screen") + 1]
                counts[screen] += 1
                frames = 0 if screen == "home" and counts[screen] < 3 else 50
                payload = {"screen": screen, "scroll_movements": 6, "gfxinfo": f"Total frames rendered: {frames}\n90th percentile: 80ms"}
                return "INSTRUMENTATION_STATUS: sitara_scroll=" + json.dumps(payload) + "\nOK (1 test)"
            return cold
        with tempfile.TemporaryDirectory() as directory, patch.object(perf_gate, "adb", side_effect=shell), patch.object(perf_gate.time, "sleep"), patch("builtins.print"):
            target = Path(directory) / "perf.json"
            perf_gate.measure("app.sitara.music", ".MainActivity", str(target))
            result = json.loads(target.read_text())
        self.assertEqual([1000] * 5, result["cold_starts"])
        self.assertEqual(3, result["scrolls"]["home"]["frame_attempts"])
        self.assertEqual(1, result["scrolls"]["library"]["frame_attempts"])
        self.assertEqual("library", result["scrolls"]["library"]["screen"])
        self.assertEqual(80, result["scrolls"]["library"]["frame_p90_ms"])

    def test_calibration_uses_three_distinct_comparable_runs_and_thirty_percent_headroom(self):
        runs = []
        for run_id, start, home, library in (("1", 1000, 50, 60), ("2", 1200, 70, 90), ("3", 1100, 60, 80)):
            result = PerfGateTest.valid_result()
            result.update(cold_start_ms=start, cold_starts=[start] * 5, run_id=run_id, environment=dict(ENVIRONMENT), revision="same-head")
            result["scrolls"]["home"]["frame_p90_ms"] = home
            result["scrolls"]["library"]["frame_p90_ms"] = library
            runs.append(result)
        limits = perf_gate.calibrate(runs)
        self.assertEqual(1560, limits["cold_start_ms"])
        self.assertEqual(91, limits["home_frame_p90_ms"])
        self.assertEqual(117, limits["library_frame_p90_ms"])
        for invalid in (runs[:2], [runs[0]] * 3):
            with self.assertRaises(ValueError):
                perf_gate.calibrate(invalid)
        runs[2]["environment"]["device"] = "other"
        with self.assertRaises(ValueError):
            perf_gate.calibrate(runs)

    def test_renderer_metadata_comes_from_surfaceflinger_instead_of_a_fixed_label(self):
        self.assertEqual("Google, Android Emulator OpenGL ES Translator (Google SwiftShader), OpenGL ES 3.0", perf_gate.renderer_info(
            "SurfaceFlinger state\nGLES: Google, Android Emulator OpenGL ES Translator (Google SwiftShader), OpenGL ES 3.0\nDisplay 0"))
        self.assertIsNone(perf_gate.renderer_info("No renderer reported"))

    def test_precalibration_validation_needs_measurement_environment_but_no_old_calibration(self):
        limits = {"cold_start_ms": 3000, "home_frame_p90_ms": 150, "library_frame_p90_ms": 150}
        result = PerfGateTest.valid_result()
        self.assertEqual([], perf_gate.check(result, limits, require_calibration=False))
        result["environment"]["renderer"] = None
        self.assertTrue(perf_gate.check(result, limits, require_calibration=False))

    def test_regression_check_requires_calibration_provenance_and_matching_environment(self):
        result = PerfGateTest.valid_result()
        limits = calibrated_limits()
        self.assertEqual([], perf_gate.check(result, limits))  # A newer revision is allowed.
        for change in ({"api": "35"}, {"fingerprint": "updated-image"}, {"density": "changed"}, {"renderer": "other"}):
            changed = PerfGateTest.valid_result()
            changed["environment"].update(change)
            self.assertIn("environment: differs from calibration; recalibration required", perf_gate.check(changed, limits))
        for missing in (None, {}, []):
            result["environment"] = missing
            self.assertIn("environment: missing or incomplete; recalibration required", perf_gate.check(result, limits))
        for missing_key in ("calibration", "run_ids", "revision", "environment", "samples"):
            broken = calibrated_limits()
            if missing_key == "calibration":
                del broken[missing_key]
            else:
                del broken["calibration"][missing_key]
            self.assertIn("thresholds: complete calibration provenance required", perf_gate.check(PerfGateTest.valid_result(), broken))

    def test_release_profile_must_retain_recorded_startup_home_and_library_methods(self):
        source = "\n".join((
            "HSPLapp/sitara/music/MainActivity;->onCreate(Landroid/os/Bundle;)V",
            "HSPLapp/sitara/music/feature/home/HomeScreenKt;->HomeScreen(Landroidx/compose/runtime/Composer;I)V",
            "HSPLapp/sitara/music/feature/library/LibraryScreenKt;->LibraryScreen(Landroidx/compose/runtime/Composer;I)V",
        ))
        mapping = "\n".join((
            "app.sitara.music.MainActivity -> app.sitara.music.MainActivity:", "    void onCreate(android.os.Bundle) -> onCreate",
            "app.sitara.music.feature.home.HomeScreenKt -> a.b:", "    1:2:void HomeScreen(androidx.compose.runtime.Composer,int):10:11 -> a",
            "app.sitara.music.feature.library.LibraryScreenKt -> c.d:", "    1:2:void LibraryScreen(androidx.compose.runtime.Composer,int):20:21 -> b",
        ))
        actual = "\n".join((
            "HSPLapp/sitara/music/MainActivity;->onCreate(Landroid/os/Bundle;)V",
            "HSPLa/b;->a(Landroidx/compose/runtime/GapComposer;)V",
            "HSPLc/d;->b(Landroidx/compose/runtime/GapComposer;)V",
        ))
        report = perf_gate.profile_coverage(source, mapping, actual)
        self.assertEqual(["HSPLa/b;->a(Landroidx/compose/runtime/GapComposer;)V"], report["home"]["release_rules"])
        self.assertEqual(["startup", "home", "library"], list(report))
        # Normal release R8 can move a recorded method under a different source owner.
        merged = mapping.replace("app.sitara.music.feature.home.HomeScreenKt -> a.b:", "app.sitara.music.OtherOwner -> a.b:")
        merged = merged.replace("void HomeScreen(", "void app.sitara.music.feature.home.HomeScreenKt.HomeScreen(")
        self.assertEqual(report, perf_gate.profile_coverage(source, merged, actual))
        for bad_source, bad_actual in ((source, actual.replace("HSPLc/d;->b", "HSPLc/d;->missing")),
                                        (source.replace(";->HomeScreen(", ";->Unknown("), actual),
                                        ("HSPLapp/sitara/music/**;->**(**)**", actual)):
            with self.assertRaises(ValueError):
                perf_gate.profile_coverage(bad_source, mapping, bad_actual)

    def test_checker_rejects_fractional_frame_and_scroll_counts(self):
        limits = calibrated_limits()
        for key in ("frames", "scroll_movements"):
            result = PerfGateTest.valid_result()
            result["scrolls"]["home"][key] = 20.5
            self.assertTrue(perf_gate.check(result, limits))

    def test_checker_fails_closed_on_malformed_data_and_uncalibrated_limits(self):
        for result in ([], None, {"scrolls": []}):
            self.assertTrue(perf_gate.check(result, {}))
        self.assertTrue(perf_gate.check(PerfGateTest.valid_result(), {"cold_start_ms": None}))


if __name__ == "__main__":
    unittest.main()
