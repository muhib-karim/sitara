import unittest
from check_automix import check


class CheckAutomixTest(unittest.TestCase):
    def test_both_sides_at_the_tempo_pass(self):
        self.assertEqual([], check("AUTOMIX CHECK INTRO bpm=126.0 confidence=0.80 start=0 end=30000 downbeat=20\nAUTOMIX CHECK OUTRO bpm=125.4 confidence=0.70 start=4000 end=34000 downbeat=5780\nAUTOMIX TRANSPORT samples=80 max_phase_error=0.03 readiness=ready\n"))

    def test_old_tempo_only_output_cannot_certify_timestamps(self): self.assertTrue(check("AUTOMIX CHECK INTRO bpm=126.0\nAUTOMIX CHECK OUTRO bpm=126.0\n"))
    def test_wrong_outro_timestamp_is_rejected(self): self.assertTrue(any("OUTRO" in p for p in check("AUTOMIX CHECK INTRO bpm=126.0 confidence=0.80 start=0 end=30000 downbeat=20\nAUTOMIX CHECK OUTRO bpm=126.0 confidence=0.80 start=0 end=30000 downbeat=20\nAUTOMIX TRANSPORT samples=80 max_phase_error=0.03 readiness=ready\n")))
    def test_unaligned_transport_is_rejected(self): self.assertTrue(any("transport" in p for p in check("AUTOMIX CHECK INTRO bpm=126.0 confidence=0.80 start=0 end=30000 downbeat=20\nAUTOMIX CHECK OUTRO bpm=126.0 confidence=0.80 start=4000 end=34000 downbeat=5780\nAUTOMIX TRANSPORT samples=80 max_phase_error=0.40 readiness=ready\n")))

    def test_a_wrong_tempo_or_a_failed_side_is_reported(self):
        out = check("AUTOMIX CHECK INTRO bpm=63.0 confidence=0.80\nAUTOMIX CHECK OUTRO FAILED nothing decoded\n")
        self.assertIn("INTRO: 63.0 BPM, expected 126", out); self.assertIn("OUTRO: no tempo found", out)


if __name__ == "__main__": unittest.main()
