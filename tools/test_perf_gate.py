import unittest

from perf_gate import MIN_FRAMES, check, frame_percentile_ms, janky_percent, total_frames, total_time_ms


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

    def test_reads_total_frames_from_gfxinfo(self):
        self.assertEqual(412, total_frames("Total frames rendered: 412\nJanky frames: 37 (8.98%)\n"))
        self.assertIsNone(total_frames("No process found"))

    def test_a_scroll_pass_with_no_frames_is_unmeasured_not_a_pass_or_a_5s_frame(self):
        # What dumpsys gfxinfo printed on CI when the emulator drew nothing (run 40235435030):
        empty = "Total frames rendered: 0\nJanky frames: 0 (0.00%)\n50th percentile: 4950ms\n90th percentile: 4950ms\n"
        self.assertEqual(0, total_frames(empty))
        self.assertEqual(4950, frame_percentile_ms(empty, 90))  # the top bucket, not a real frame time
        limits = {"cold_start_ms": 3500, "frame_p90_ms": 250}
        self.assertEqual(
            [f"frame_p90_ms: not measured (0 frames rendered in 3 scroll passes, need {MIN_FRAMES})"],
            check({"cold_start_ms": 1424, "frames_rendered": 0, "frame_attempts": 3, "frame_p90_ms": None}, limits),
        )

    def test_a_real_slow_frame_time_still_fails(self):
        limits = {"cold_start_ms": 3500, "frame_p90_ms": 250}
        self.assertEqual(
            ["frame_p90_ms: 400 is over 250"],
            check({"cold_start_ms": 1424, "frames_rendered": 300, "frame_attempts": 1, "frame_p90_ms": 400}, limits),
        )


if __name__ == "__main__":
    unittest.main()
