"""CI-only capture of the real Compose UI with a debug-only fake queue."""

import pathlib
import re
import subprocess
import time
import xml.etree.ElementTree as ET

OUTPUT = pathlib.Path("artifacts/device-screens")
ACTIVITY = "app.sitara.music/.DeviceCaptureActivity"
SCREENS = {
    "home": "Good evening",
    "player": "Collapse player",
    "lyrics": "Every window keeps a spark",
    "library": "Liked songs",
    "mini": "Open player",
    "settings": "Appearance",
    "search": "Recent searches",
    "phone": "Second Light",
}

# The same app in Bangla (the per-app language of Android 13 and later), checked by Bangla labels.
BANGLA_SCREENS = {
    "home": "হোম",
    "library": "পছন্দের গান",
    "settings": "চেহারা",
    "player": "প্লেয়ার ছোট করুন",
}


def adb(*args, binary=False):
    return subprocess.run(
        ["adb", *args], check=True, capture_output=True, text=not binary, timeout=30
    ).stdout


def has_anr(root):
    texts = [node.get("text", "").replace("\u2019", "'") for node in root.iter("node")]
    return any("isn't responding" in text for text in texts)


def anr_wait_button(root):
    """Centre of the "Wait" button when a system "isn't responding" dialog is showing, else None."""
    if not has_anr(root):
        return None
    for node in root.iter("node"):
        if node.get("text") == "Wait":
            left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
            return (left + right) // 2, (top + bottom) // 2
    return None


def fresh_hierarchy():
    # DumpCommand may return normally without writing when the UI never becomes idle.
    adb("shell", "rm", "-f", "/sdcard/sitara-window.xml")
    adb("shell", "uiautomator", "dump", "/sdcard/sitara-window.xml")
    return adb("shell", "cat", "/sdcard/sitara-window.xml")


def wait_for_screen(screen, expected, timeout=30):
    deadline = time.monotonic() + timeout
    while True:
        try:
            hierarchy = fresh_hierarchy()
            root = ET.fromstring(hierarchy)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError):
            root = None
        if root is not None:
            labels = [
                node.get(key, "")
                for node in root.iter("node")
                for key in ("text", "content-desc")
            ]
            # An overloaded emulator can ANR the launcher on top of the app; let it keep running.
            wait = anr_wait_button(root)
            if wait:
                adb("shell", "input", "tap", str(wait[0]), str(wait[1]))
            # Loaded app nodes may remain visible to accessibility behind the dialog.
            elif not has_anr(root) and f"Device capture: {screen}" in labels and any(expected in label for label in labels):
                return hierarchy
        if time.monotonic() >= deadline:
            raise RuntimeError(f"The {screen} screen did not become ready")
        time.sleep(0.5)


def bounds(root, label):
    """(left, top, right, bottom) of the first node whose text or content description is [label], else None."""
    for node in root.iter("node"):
        if label in (node.get("text"), node.get("content-desc")):
            return tuple(map(int, re.findall(r"\d+", node.get("bounds", ""))))
    return None


def hidden_under_dock(row, dock):
    """Whether a row's bottom edge reaches below the top of the dock (the mini player is the dock's top part)."""
    return row[3] > dock[1]


def check_local_index(root):
    """The fixture files, indexed through MediaStore: each song once (a copy sits in a second folder), the untagged file under its name."""
    # Each song row describes itself as "<title> by <artist>"; its More button names the title too, so rows are matched whole.
    rows = [node.get("content-desc") for node in root.iter("node")]
    for row in ("Saffron Morning by Tara Lane", "Second Light by Tara Lane", "field recording 03 by Unknown artist"):
        found = rows.count(row)
        if found != 1:
            raise RuntimeError(f"{row} is listed {found} times on On this phone, not once")


LAST_SETTINGS_ROW = "Export to a folder"


def swipe_up():
    adb("shell", "input", "swipe", "540", "1700", "540", "500", "300")
    time.sleep(1)


def scroll_to_end(screen):
    """
    Swipes until the last Settings row shows, then once more: the row is listed as soon as its top edge appears,
    maybe behind the dock, and the dock check needs the page at its end. How far a fling goes depends on the emulator.
    """
    for _ in range(14):
        swipe_up()
        try:
            wait_for_screen(screen, LAST_SETTINGS_ROW, timeout=2)
            break
        except RuntimeError:
            pass
    swipe_up()
    return wait_for_screen(screen, LAST_SETTINGS_ROW)


def type_then_close_keyboard(screen, hierarchy, while_typing):
    """Types a query, calls [while_typing] with the keyboard up, then closes the keyboard with Back, as a listener does."""
    for node in ET.fromstring(hierarchy).iter("node"):
        if node.get("class") == "android.widget.EditText":
            left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds", "")))
            adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
            break
    else:
        raise RuntimeError("No search field on the search screen")
    time.sleep(1.5)
    adb("shell", "input", "text", "night")
    time.sleep(1.5)
    while_typing()
    adb("shell", "input", "keyevent", "4")
    time.sleep(2)
    return wait_for_screen(screen, "Songs")


def launch_and_wait(screen, expected, dark, timeout):
    for attempt in range(2):
        adb("shell", "am", "force-stop", "app.sitara.music")
        adb(
            "shell", "am", "start", "-W", "-n", ACTIVITY,
            "--es", "screen", screen, "--ez", "dark", str(dark).lower(),
            "--ez", "reduced", "false",
        )
        try:
            return wait_for_screen(screen, expected, timeout)
        except RuntimeError:
            if attempt == 1:
                raise


def save(name, hierarchy):
    marker = next(node.get("content-desc") for node in ET.fromstring(hierarchy).iter("node")
                  if node.get("content-desc", "").startswith("Device capture: "))
    for _ in range(3):
        png = adb("exec-out", "screencap", "-p", binary=True)
        if not png.startswith(b"\x89PNG\r\n\x1a\n"):
            raise RuntimeError("adb did not return a PNG")
        # A system dialog may arrive after readiness. Validate after taking the image,
        # discard obstructed captures, and retain the matching fresh hierarchy.
        try:
            current = fresh_hierarchy()
            root = ET.fromstring(current)
        except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError):
            time.sleep(0.5)
            continue
        wait = anr_wait_button(root)
        if wait:
            adb("shell", "input", "tap", str(wait[0]), str(wait[1]))
        elif not has_anr(root) and any(node.get("content-desc") == marker for node in root.iter("node")):
            (OUTPUT / f"{name}.png").write_bytes(png)
            (OUTPUT / f"{name}.xml").write_text(current)
            return
        time.sleep(0.5)
    raise RuntimeError(f"Could not capture unobstructed {name}")


def capture_bangla():
    """Home, Library, Settings and Now Playing with the app's language set to Bangla, then back to the phone's."""
    if not BANGLA_SCREENS:
        return
    adb("shell", "cmd", "locale", "set-app-locales", "app.sitara.music", "--locales", "bn")
    time.sleep(2)
    try:
        for screen, expected in BANGLA_SCREENS.items():
            hierarchy = launch_and_wait(screen, expected, True, 30)
            time.sleep(1)
            save(f"{screen}_bn_dark", hierarchy)
    finally:
        adb("shell", "cmd", "locale", "set-app-locales", "app.sitara.music", "--locales", "")


def main():
    OUTPUT.mkdir(parents=True, exist_ok=True)
    timeout = 90  # the first launch also waits out a cold emulator
    buttons = False
    try:
        passes = [(theme, screen, "") for theme in ("dark", "light") for screen in SCREENS]
        # Three-button navigation draws its own bar, where the system may add a contrast scrim.
        passes += [(theme, screen, "_buttons") for theme in ("dark", "light") for screen in ("settings", "search") if screen in SCREENS]
        for theme, screen, nav in passes:
            if nav and not buttons:
                adb("shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.systemui.navbar.threebutton")
                time.sleep(3)
                buttons = True
            name = f"{screen}{nav}_{theme}"
            expected = SCREENS[screen]
            hierarchy = launch_and_wait(screen, expected, theme == "dark", timeout)
            timeout = 30
            time.sleep(1)
            if screen == "search":
                hierarchy = type_then_close_keyboard(screen, hierarchy, lambda: save(f"search_typing{nav}_{theme}", hierarchy))
            if screen == "settings":
                hierarchy = scroll_to_end(screen)
            save(name, hierarchy)
            if screen == "phone":
                check_local_index(ET.fromstring(hierarchy))
            if screen == "settings":
                root = ET.fromstring(hierarchy)
                row, dock = bounds(root, LAST_SETTINGS_ROW), bounds(root, "Open player")
                print(f"{name}: last row {row}, mini player {dock}")
                if row is None or dock is None or hidden_under_dock(row, dock):
                    raise RuntimeError(f"The last Settings row is not clear of the mini player ({name})")
        capture_bangla()
    finally:
        # Raw bytes: logcat can carry non-UTF-8 output from any process, which must not fail a finished capture.
        (OUTPUT / "logcat.txt").write_bytes(adb("logcat", "-d", "-v", "brief", binary=True))


if __name__ == "__main__":
    main()
