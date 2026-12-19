import json, tempfile, unittest
from pathlib import Path
from unittest.mock import patch
import perf_gate
from perf_gate import check, frame_percentile_ms, janky_percent, total_frames, total_time_ms

ENV = {"api": "34", "device": "pixel_6", "fingerprint": "api34-image", "abi": "x86_64", "size": "Physical size: 1080x2400", "density": "Physical density: 420", "airplane_mode": "1", "renderer": "swiftshader_indirect", "variant": "benchmark-minified"}
calibrated_limits = lambda cold=3000, home=150, library=150: {"cold_start_ms": cold, "home_frame_p90_ms": home, "library_frame_p90_ms": library, "calibration": {"run_ids": ["1", "2", "3"], "revision": "calibration-head", "environment": dict(ENV), "samples": {"cold_start_ms": [2000] * 3, "home_frame_p90_ms": [90] * 3, "library_frame_p90_ms": [90] * 3}}}

class PerfGateTest(unittest.TestCase):
    valid_result = staticmethod(lambda: {"cold_start_ms": 2500, "cold_starts": [2500] * 5, "environment": dict(ENV), "revision": "current-head", "scrolls": {s: {"screen": s, "frame_p90_ms": 90, "frames": 120, "scroll_movements": 12} for s in ("home", "library")}})
    def test_reads_total_time_from_am_start(self): self.assertEqual(1834, total_time_ms("Starting: Intent { cmp=app.sitara.music/.MainActivity }\nStatus: ok\nLaunchState: COLD\nTotalTime: 1834\nWaitTime: 1840\n")); self.assertIsNone(total_time_ms("Error: Activity not started"))
    def test_reads_janky_share_from_gfxinfo(self): self.assertEqual(8.98, janky_percent("Total frames rendered: 412\nJanky frames: 37 (8.98%)\n50th percentile: 9ms\n")); self.assertIsNone(janky_percent("No process found"))
    def test_reads_frame_percentiles_from_gfxinfo(self):
        out = "Janky frames: 412 (100.00%)\n50th percentile: 57ms\n90th percentile: 89ms\n95th percentile: 101ms\n"
        self.assertEqual(57, frame_percentile_ms(out, 50)); self.assertEqual(89, frame_percentile_ms(out, 90)); self.assertIsNone(frame_percentile_ms("nothing", 90))
    def test_rejects_warm_or_failed_launches(self): self.assertIsNone(total_time_ms("Status: ok\nLaunchState: WARM\nTotalTime: 50")); self.assertIsNone(total_time_ms("Status: timeout\nLaunchState: COLD\nTotalTime: 50"))
    def test_requires_five_finite_cold_starts_and_both_scrolling_journeys(self):
        lims = calibrated_limits(); self.assertEqual([], check(self.valid_result(), lims))
        for v in (float("nan"), float("inf"), -1, None): r = self.valid_result(); r["cold_start_ms"] = v; self.assertTrue(check(r, lims))
        for k in ("home", "library"): r = self.valid_result(); del r["scrolls"][k]; self.assertTrue(check(r, lims))
        r = self.valid_result(); r["cold_starts"] = [2500]; self.assertTrue(check(r, lims))
    def test_rejects_wrong_screen_empty_scrolls_and_regressions(self):
        lims = calibrated_limits()
        for f, v in (("screen", "error"), ("frames", 0), ("scroll_movements", 0), ("frame_p90_ms", 200), ("frame_p90_ms", float("nan"))): r = self.valid_result(); r["scrolls"]["library"][f] = v; self.assertTrue(check(r, lims), (f, v))
        r = self.valid_result(); r["cold_starts"] = [3100] * 5; r["cold_start_ms"] = 3100; self.assertTrue(check(r, lims))
    def test_reads_total_frames_from_gfxinfo(self): self.assertEqual(412, total_frames("Total frames rendered: 412\nJanky frames: 37 (8.98%)\n")); self.assertIsNone(total_frames("No process found"))
    def test_a_scroll_pass_with_no_frames_is_unmeasured_not_a_pass_or_a_5s_frame(self):
        empty = "Total frames rendered: 0\nJanky frames: 0 (0.00%)\n50th percentile: 4950ms\n90th percentile: 4950ms\n"
        self.assertEqual(0, total_frames(empty)); self.assertEqual(4950, frame_percentile_ms(empty, 90))
        r = self.valid_result(); r["scrolls"]["home"].update(frames=0, frame_p90_ms=None); self.assertEqual(["home: insufficient frames", "home: frame time not measured"], check(r, calibrated_limits(3500, 250, 250)))
    def test_a_real_slow_frame_time_still_fails(self): r = self.valid_result(); r["scrolls"]["home"]["frame_p90_ms"] = 400; self.assertEqual(["home: frame time 400 is over 250"], check(r, calibrated_limits(3500, 250, 250)))

class RecordedJourneysTest(unittest.TestCase):
    def test_scroll_result_requires_instrumentation_completion_and_valid_payload(self):
        p = {"screen": "library", "scroll_movements": 4, "gfxinfo": "Total frames rendered: 60\n90th percentile: 70ms"}; out = "INSTRUMENTATION_STATUS: sitara_scroll=" + json.dumps(p) + "\nOK (1 test)\n"
        self.assertEqual(p, perf_gate.scroll_payload(out))
        for bad in (out.replace("OK (1 test)", "FAILURES!!!"), "OK (1 test)", "INSTRUMENTATION_STATUS: sitara_scroll={}\nOK (1 test)"): self.assertIsNone(perf_gate.scroll_payload(bad))
    def test_collector_retries_zero_frames_and_records_independent_destinations(self):
        cnts = {"home": 0, "library": 0}
        def shell(*a):
            if a[:2] != ("am", "instrument"): return "Status: ok\nLaunchState: COLD\nTotalTime: 1000"
            s = a[a.index("screen") + 1]; cnts[s] += 1; f = 0 if s == "home" and cnts[s] < 3 else 50
            return "INSTRUMENTATION_STATUS: sitara_scroll=" + json.dumps({"screen": s, "scroll_movements": 6, "gfxinfo": f"Total frames rendered: {f}\n90th percentile: 80ms"}) + "\nOK (1 test)"
        with tempfile.TemporaryDirectory() as d, patch.object(perf_gate, "adb", side_effect=shell), patch.object(perf_gate.time, "sleep"), patch("builtins.print"):
            t = Path(d) / "perf.json"; perf_gate.measure("app.sitara.music", ".MainActivity", str(t)); res = json.loads(t.read_text())
        self.assertEqual([1000] * 5, res["cold_starts"]); self.assertEqual((3, 1, "library", 80), (res["scrolls"]["home"]["frame_attempts"], res["scrolls"]["library"]["frame_attempts"], res["scrolls"]["library"]["screen"], res["scrolls"]["library"]["frame_p90_ms"]))
    def test_calibration_uses_three_distinct_comparable_runs_and_thirty_percent_headroom(self):
        runs = []
        for rid, st, h, lib in (("1", 1000, 50, 60), ("2", 1200, 70, 90), ("3", 1100, 60, 80)):
            r = PerfGateTest.valid_result(); r.update(cold_start_ms=st, cold_starts=[st] * 5, run_id=rid, environment=dict(ENV), revision="same-head"); r["scrolls"]["home"]["frame_p90_ms"], r["scrolls"]["library"]["frame_p90_ms"] = h, lib; runs.append(r)
        lims = perf_gate.calibrate(runs); self.assertEqual((1560, 91, 117), (lims["cold_start_ms"], lims["home_frame_p90_ms"], lims["library_frame_p90_ms"]))
        for bad in (runs[:2], [runs[0]] * 3):
            with self.assertRaises(ValueError): perf_gate.calibrate(bad)
        runs[2]["environment"]["device"] = "other"
        with self.assertRaises(ValueError): perf_gate.calibrate(runs)
    def test_renderer_metadata_comes_from_surfaceflinger_instead_of_a_fixed_label(self):
        self.assertEqual("Google, Android Emulator OpenGL ES Translator (Google SwiftShader), OpenGL ES 3.0", perf_gate.renderer_info("SurfaceFlinger state\nGLES: Google, Android Emulator OpenGL ES Translator (Google SwiftShader), OpenGL ES 3.0\nDisplay 0"))
        self.assertIsNone(perf_gate.renderer_info("No renderer reported"))
    def test_precalibration_validation_needs_measurement_environment_but_no_old_calibration(self):
        lims = {"cold_start_ms": 3000, "home_frame_p90_ms": 150, "library_frame_p90_ms": 150}; r = PerfGateTest.valid_result()
        self.assertEqual([], perf_gate.check(r, lims, require_calibration=False)); r["environment"]["renderer"] = None; self.assertTrue(perf_gate.check(r, lims, require_calibration=False))
    def test_regression_check_requires_calibration_provenance_and_matching_environment(self):
        r, lims = PerfGateTest.valid_result(), calibrated_limits(); self.assertEqual([], perf_gate.check(r, lims))
        for chg in ({"api": "35"}, {"fingerprint": "updated-image"}, {"density": "changed"}, {"renderer": "other"}):
            c = PerfGateTest.valid_result(); c["environment"].update(chg); self.assertIn("environment: differs from calibration; recalibration required", perf_gate.check(c, lims))
        for miss in (None, {}, []): r["environment"] = miss; self.assertIn("environment: missing or incomplete; recalibration required", perf_gate.check(r, lims))
        for mk in ("calibration", "run_ids", "revision", "environment", "samples"):
            b = calibrated_limits(); (b.pop(mk) if mk == "calibration" else b["calibration"].pop(mk))
            self.assertIn("thresholds: complete calibration provenance required", perf_gate.check(PerfGateTest.valid_result(), b))
    def test_release_profile_must_retain_recorded_startup_home_and_library_methods(self):
        src = "HSPLapp/sitara/music/MainActivity;->onCreate(Landroid/os/Bundle;)V\nHSPLapp/sitara/music/feature/home/HomeScreenKt;->HomeScreen(Landroidx/compose/runtime/Composer;I)V\nHSPLapp/sitara/music/feature/library/LibraryScreenKt;->LibraryScreen(Landroidx/compose/runtime/Composer;I)V"
        mp = "app.sitara.music.MainActivity -> app.sitara.music.MainActivity:\n    void onCreate(android.os.Bundle) -> onCreate\napp.sitara.music.feature.home.HomeScreenKt -> a.b:\n    1:2:void HomeScreen(androidx.compose.runtime.Composer,int):10:11 -> a\napp.sitara.music.feature.library.LibraryScreenKt -> c.d:\n    1:2:void LibraryScreen(androidx.compose.runtime.Composer,int):20:21 -> b"
        act = "HSPLapp/sitara/music/MainActivity;->onCreate(Landroid/os/Bundle;)V\nHSPLa/b;->a(Landroidx/compose/runtime/GapComposer;)V\nHSPLc/d;->b(Landroidx/compose/runtime/GapComposer;)V"
        rep = perf_gate.profile_coverage(src, mp, act); self.assertEqual(["HSPLa/b;->a(Landroidx/compose/runtime/GapComposer;)V"], rep["home"]["release_rules"]); self.assertEqual(["startup", "home", "library"], list(rep))
        self.assertEqual(rep, perf_gate.profile_coverage(src, mp.replace("app.sitara.music.feature.home.HomeScreenKt -> a.b:", "app.sitara.music.OtherOwner -> a.b:").replace("void HomeScreen(", "void app.sitara.music.feature.home.HomeScreenKt.HomeScreen("), act))
        for bs, ba in ((src, act.replace("HSPLc/d;->b", "HSPLc/d;->missing")), (src.replace(";->HomeScreen(", ";->Unknown("), act), ("HSPLapp/sitara/music/**;->**(**)**", act)):
            with self.assertRaises(ValueError): perf_gate.profile_coverage(bs, mp, ba)
    def test_checker_rejects_fractional_frame_and_scroll_counts(self):
        lims = calibrated_limits()
        for k in ("frames", "scroll_movements"): r = PerfGateTest.valid_result(); r["scrolls"]["home"][k] = 20.5; self.assertTrue(perf_gate.check(r, lims))
    def test_checker_fails_closed_on_malformed_data_and_uncalibrated_limits(self):
        for r in ([], None, {"scrolls": []}): self.assertTrue(perf_gate.check(r, {}))
        self.assertTrue(perf_gate.check(PerfGateTest.valid_result(), {"cold_start_ms": None}))

if __name__ == "__main__": unittest.main()
