"""Exercise the benchmark's rendered-position verifier on the host JDK."""
from pathlib import Path
import subprocess
import tempfile
import unittest


class ScrollEvidenceTest(unittest.TestCase):
    def test_rendered_positions_reject_stationary_ambiguous_and_unrelated_changes(self):
        root = Path(__file__).resolve().parents[1]
        with tempfile.TemporaryDirectory() as output:
            subprocess.run([
                "javac", "-d", output,
                str(root / "benchmark/src/main/java/app/sitara/music/benchmark/ScrollEvidence.java"),
                str(root / "benchmark/src/test/java/app/sitara/music/benchmark/ScrollEvidenceTest.java"),
            ], check=True, capture_output=True, text=True)
            result = subprocess.run(["java", "-cp", output, "app.sitara.music.benchmark.ScrollEvidenceTest"], capture_output=True, text=True)
            self.assertEqual(0, result.returncode, result.stdout + result.stderr)
