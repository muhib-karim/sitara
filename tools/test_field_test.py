import struct
import tempfile
import unittest
import wave
from pathlib import Path

import field_test as ft


def _make_fake_apk(path: Path, block_ids: list[int]) -> None:
    pairs = bytearray()
    for pid in block_ids:
        payload = b"x" * 16
        pairs += struct.pack("<Q", 4 + len(payload))
        pairs += struct.pack("<I", pid)
        pairs += payload
    size_of_block = len(pairs) + 24
    block = struct.pack("<Q", size_of_block) + bytes(pairs) + struct.pack("<Q", size_of_block) + b"APK Sig Block 42"
    path.write_bytes(b"PK\x03\x04dummy" + block + b"PK\x05\x06" + b"\x00" * 18)


class FieldTestToolsTest(unittest.TestCase):
    def test_apk_audit_detects_signed_clean_and_dependency_info_blocker(self):
        with tempfile.TemporaryDirectory() as tmp:
            clean_apk = Path(tmp) / "clean.apk"
            _make_fake_apk(clean_apk, [ft.APK_SIG_V2_ID])
            info = ft.inspect_apk_signing_block(clean_apk)
            self.assertTrue(info["has_v2_or_v3"])
            self.assertFalse(info["has_dependency_info"])

            dirty_apk = Path(tmp) / "dirty.apk"
            _make_fake_apk(dirty_apk, [ft.APK_SIG_V2_ID, ft.DEPENDENCY_INFO_BLOCK_ID])
            dirty = ft.inspect_apk_signing_block(dirty_apk)
            self.assertTrue(dirty["has_v2_or_v3"])
            self.assertTrue(dirty["has_dependency_info"])

            unsigned_apk = Path(tmp) / "unsigned.apk"
            unsigned_apk.write_bytes(b"PK\x03\x04no-sig-block")
            uns = ft.inspect_apk_signing_block(unsigned_apk)
            self.assertFalse(uns["has_block"])
            self.assertFalse(uns["has_v2_or_v3"])

    def test_write_test_wav_creates_valid_48k_stereo_pcm(self):
        with tempfile.TemporaryDirectory() as tmp:
            wav = Path(tmp) / "tone.wav"
            ft.write_test_wav(wav, seconds=0.5, sample_rate=48_000)
            with wave.open(str(wav), "rb") as wf:
                self.assertEqual(2, wf.getnchannels())
                self.assertEqual(2, wf.getsampwidth())
                self.assertEqual(48_000, wf.getframerate())
                self.assertEqual(24_000, wf.getnframes())


if __name__ == "__main__":
    unittest.main()
