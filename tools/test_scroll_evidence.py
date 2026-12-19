from pathlib import Path
import subprocess, tempfile, unittest


class ScrollEvidenceTest(unittest.TestCase):
    def test_rendered_positions_reject_stationary_ambiguous_and_unrelated_changes(self):
        root = Path(__file__).resolve().parents[1]
        with tempfile.TemporaryDirectory() as out:
            subprocess.run(["javac", "-d", out, str(root / "benchmark/src/main/java/app/sitara/music/benchmark/ScrollEvidence.java"), str(root / "benchmark/src/test/java/app/sitara/music/benchmark/ScrollEvidenceTest.java")], check=True, capture_output=True, text=True)
            res = subprocess.run(["java", "-cp", out, "app.sitara.music.benchmark.ScrollEvidenceTest"], capture_output=True, text=True)
            self.assertEqual(0, res.returncode, res.stdout + res.stderr)
