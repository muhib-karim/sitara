import json
import os
import unittest

from perf_gate import check, frame_percentile_ms, janky_percent, total_time_ms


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

    def test_gates_fail_past_their_threshold_or_when_unmeasured(self):
        limits = {"cold_start_ms": 3000, "frame_p90_ms": 150}
        self.assertEqual([], check({"cold_start_ms": 2500, "frame_p90_ms": 90, "janky_frames_percent": 100.0}, limits))
        self.assertEqual(
            ["cold_start_ms: 3200 is over 3000", "frame_p90_ms: not measured"],
            check({"cold_start_ms": 3200, "frame_p90_ms": None}, limits),
        )


class PerfGateLimitsTest(unittest.TestCase):
    def test_missing_cold_starts_fail_the_gate(self):
        limits = {"cold_start_ms": 2000, "frame_p90_ms": 200}
        self.assertEqual(
            ["cold_start_ms: only 1 of 5 cold starts measured"],
            check({"cold_start_ms": 1300, "cold_starts": [1300], "frame_p90_ms": 150}, limits),
        )
        self.assertEqual([], check({"cold_start_ms": 1300, "cold_starts": [1300, 1290, 1310, 1320, 1280], "frame_p90_ms": 150}, limits))

    def test_thresholds_file_stays_tight(self):
        # Loosening a limit shows up in review as a change to this test, with its reason.
        with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "perf-thresholds.json"), encoding="utf-8") as f:
            limits = json.load(f)
        self.assertLessEqual(limits["cold_start_ms"], 2000)
        self.assertLessEqual(limits["frame_p90_ms"], 200)


if __name__ == "__main__":
    unittest.main()
