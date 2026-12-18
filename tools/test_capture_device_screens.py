import importlib.util, pathlib, subprocess, tempfile, unittest, xml.etree.ElementTree as ET
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("capture", pathlib.Path(__file__).with_name("capture-device-screens.py"))
capture = importlib.util.module_from_spec(spec); spec.loader.exec_module(capture)
READY = '<hierarchy><node content-desc="Device capture: home"/><node text="Good evening"/></hierarchy>'
ANR = '<hierarchy><node text="Pixel Launcher isn\u2019t responding" bounds="[63,1000][1017,1100]"/><node text="Close app" bounds="[63,1150][1017,1280]"/><node text="Wait" bounds="[63,1280][1017,1410]"/></hierarchy>'

class CaptureReadinessTest(unittest.TestCase):
    def test_ready_marker_alone_does_not_accept_the_wrong_screen(self):
        with patch.object(capture, "adb", return_value='<hierarchy><node content-desc="Device capture: lyrics" text="Starlit Avenue"/></hierarchy>'), patch.object(capture.time, "sleep"):
            with self.assertRaisesRegex(RuntimeError, "lyrics"): capture.wait_for_screen("lyrics", "Every window keeps a spark", timeout=0)
    def test_lyrics_require_loaded_data_and_visible_lyric_text(self):
        xml = '<hierarchy><node content-desc="Device capture: lyrics"/><node text="Every window keeps a spark"/></hierarchy>'
        with patch.object(capture, "adb", return_value=xml): self.assertEqual(xml, capture.wait_for_screen("lyrics", "Every window keeps a spark"))
    def test_retries_a_transient_incomplete_hierarchy(self):
        xml = '<hierarchy><node content-desc="Device capture: library"/><node text="Night Drive"/></hierarchy>'
        with patch.object(capture, "adb", side_effect=["", "", "incomplete", "", "", xml]), patch.object(capture.time, "sleep"): self.assertEqual(xml, capture.wait_for_screen("library", "Night Drive"))
    def test_destination_without_fixture_marker_is_rejected(self):
        with patch.object(capture, "adb", return_value='<hierarchy><node text="Library"/></hierarchy>'), patch.object(capture.time, "sleep"):
            with self.assertRaisesRegex(RuntimeError, "library"): capture.wait_for_screen("library", "Library", timeout=0)
    def test_bounds_reads_the_first_node_with_the_label(self):
        r = ET.fromstring('<hierarchy><node text="Storage used" bounds="[42,1800][700,1860]"/><node content-desc="Open player" bounds="[30,1900][1050,2060]"/></hierarchy>')
        self.assertEqual((42, 1800, 700, 1860), capture.bounds(r, "Storage used")); self.assertEqual((30, 1900, 1050, 2060), capture.bounds(r, "Open player")); self.assertIsNone(capture.bounds(r, "Downloads"))
    def test_a_row_reaching_below_the_dock_top_is_hidden(self):
        dock = (30, 1900, 1050, 2060); self.assertFalse(capture.hidden_under_dock((42, 1800, 700, 1900), dock)); self.assertTrue(capture.hidden_under_dock((42, 1850, 700, 1910), dock))
    def test_logcat_with_non_utf8_bytes_is_saved_as_is(self):
        raw = b"I/proc: \xc0\xff\n"
        def run(cmd, **kw):
            if kw.get("text"): raw.decode("utf-8")
            return subprocess.CompletedProcess(cmd, 0, stdout=raw)
        with tempfile.TemporaryDirectory() as out, patch.object(capture, "OUTPUT", pathlib.Path(out)), patch.dict(capture.SCREENS, clear=True), patch.dict(capture.BANGLA_SCREENS, clear=True), patch.object(capture.subprocess, "run", side_effect=run):
            capture.main(); self.assertEqual(raw, (pathlib.Path(out) / "logcat.txt").read_bytes())

class AnrDialogTest(unittest.TestCase):
    def test_loaded_app_behind_anr_is_not_accepted(self):
        ob, dis = ANR.replace('</hierarchy>', READY.removeprefix('<hierarchy>')), False
        def adb(*a, **kw): nonlocal dis; dis = dis or a[:3] == ("shell", "input", "tap"); return READY if dis else ob
        with patch.object(capture, "adb", side_effect=adb), patch.object(capture.time, "sleep"): self.assertEqual(READY, capture.wait_for_screen("home", "Good evening")); self.assertTrue(dis)
    def test_anr_arriving_after_readiness_is_removed_before_publishing_capture(self):
        pngs, dis = iter([b"\x89PNG\r\n\x1a\nobstructed", b"\x89PNG\r\n\x1a\nclear"]), False
        def adb(*a, **kw): nonlocal dis; dis = dis or a[:3] == ("shell", "input", "tap"); return next(pngs) if a[:2] == ("exec-out", "screencap") else (READY if dis else ANR)
        with tempfile.TemporaryDirectory() as out, patch.object(capture, "OUTPUT", pathlib.Path(out)), patch.object(capture, "adb", side_effect=adb), patch.object(capture.time, "sleep"):
            capture.save("home_dark", READY); self.assertEqual(b"\x89PNG\r\n\x1a\nclear", (pathlib.Path(out) / "home_dark.png").read_bytes()); self.assertEqual(READY, (pathlib.Path(out) / "home_dark.xml").read_text())
    def test_persistent_anr_never_publishes_an_obstructed_capture(self):
        with tempfile.TemporaryDirectory() as out, patch.object(capture, "OUTPUT", pathlib.Path(out)), patch.object(capture, "adb", side_effect=lambda *a, **kw: b"\x89PNG\r\n\x1a\nobstructed" if kw.get("binary") else ANR), patch.object(capture.time, "sleep"):
            with self.assertRaisesRegex(RuntimeError, "unobstructed"): capture.save("home_dark", READY); self.assertFalse((pathlib.Path(out) / "home_dark.png").exists())
    def test_dump_that_returns_without_writing_cannot_reuse_old_ready_xml(self):
        rx = READY
        def adb(*a, **kw):
            nonlocal rx
            if kw.get("binary"): return b"\x89PNG\r\n\x1a\nobstructed"
            if a[:3] == ("shell", "rm", "-f"): rx = None; return ""
            if a[:2] == ("shell", "cat"):
                if rx is None: raise subprocess.CalledProcessError(1, a)
                return rx
            return ""
        with tempfile.TemporaryDirectory() as out, patch.object(capture, "OUTPUT", pathlib.Path(out)), patch.object(capture, "adb", side_effect=adb), patch.object(capture.time, "sleep"):
            with self.assertRaisesRegex(RuntimeError, "unobstructed"): capture.save("home_dark", READY); self.assertFalse((pathlib.Path(out) / "home_dark.png").exists())
    def test_finds_the_wait_button_of_a_system_anr_dialog(self): self.assertEqual((540, 1345), capture.anr_wait_button(ET.fromstring(ANR)))
    def test_matches_the_straight_apostrophe_too(self): self.assertEqual((50, 25), capture.anr_wait_button(ET.fromstring('<hierarchy><node text="App isn\'t responding"/><node text="Wait" bounds="[0,0][100,50]"/></hierarchy>')))
    def test_a_wait_label_without_an_anr_title_is_not_a_dialog(self): self.assertIsNone(capture.anr_wait_button(ET.fromstring('<hierarchy><node text="Wait" bounds="[0,0][100,50]"/></hierarchy>')))
    def test_waiting_for_a_screen_taps_wait_on_an_anr_dialog(self):
        calls = []
        with patch.object(capture, "adb", side_effect=lambda *a, **kw: (calls.append(a), (READY if ("shell", "input", "tap", "540", "1345") in calls else ANR) if a[:2] == ("shell", "cat") else "")[1]), patch.object(capture.time, "sleep"): self.assertEqual(READY, capture.wait_for_screen("home", "Good evening"))
        self.assertIn(("shell", "input", "tap", "540", "1345"), calls)
    def test_a_screen_that_misses_its_deadline_is_launched_once_more(self):
        waits = iter([RuntimeError("The home screen did not become ready"), READY])
        with patch.object(capture, "adb") as adb, patch.object(capture, "wait_for_screen", side_effect=lambda s, e, t: (_ for _ in ()).throw(r) if isinstance(r := next(waits), Exception) else r):
            self.assertEqual(READY, capture.launch_and_wait("home", "Good evening", dark=True, timeout=90))
        self.assertEqual(2, len([c for c in adb.call_args_list if c.args[:2] == ("shell", "am") and c.args[2] == "start"]))

class LocalIndexCheckTest(unittest.TestCase):
    def test_the_fixtures_indexed_once_each_with_the_untagged_file_named_after_itself(self):
        capture.check_local_index(ET.fromstring('<hierarchy><node content-desc="Saffron Morning by Tara Lane"/><node content-desc="More options for Saffron Morning"/><node content-desc="Second Light by Tara Lane"/><node content-desc="field recording 03 by Unknown artist"/></hierarchy>'))
    def test_a_duplicate_listed_twice_fails(self):
        with self.assertRaisesRegex(RuntimeError, "Saffron Morning by Tara Lane is listed 2 times"):
            capture.check_local_index(ET.fromstring('<hierarchy><node content-desc="Saffron Morning by Tara Lane"/><node content-desc="Saffron Morning by Tara Lane"/><node content-desc="Second Light by Tara Lane"/><node content-desc="field recording 03 by Unknown artist"/></hierarchy>'))
    def test_a_file_without_tags_must_fall_back_to_its_name_and_an_unknown_artist(self):
        with self.assertRaisesRegex(RuntimeError, "field recording 03 by Unknown artist"):
            capture.check_local_index(ET.fromstring('<hierarchy><node content-desc="Saffron Morning by Tara Lane"/><node content-desc="Second Light by Tara Lane"/><node content-desc="field recording 03 by &lt;unknown&gt;"/></hierarchy>'))

if __name__ == "__main__": unittest.main()
