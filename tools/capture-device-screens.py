import pathlib, re, subprocess, time, xml.etree.ElementTree as ET

OUTPUT, ACTIVITY, LAST_SETTINGS_ROW = pathlib.Path("artifacts/device-screens"), "app.sitara.music/.DeviceCaptureActivity", "Sitara Connect"
SCREENS = {"home": "Good evening", "player": "Collapse player", "lyrics": "Every window keeps a spark", "library": "Liked songs", "mini": "Open player", "settings": "Appearance", "search": "Recent searches", "phone": "Second Light"}
BANGLA_SCREENS = {"home": "হোম", "library": "পছন্দের গান", "settings": "চেহারা", "player": "প্লেয়ার ছোট করুন"}

adb = lambda *a, binary=False: subprocess.run(["adb", *a], check=True, capture_output=True, text=not binary, timeout=30).stdout
has_anr = lambda root: any("isn't responding" in n.get("text", "").replace("\u2019", "'") for n in root.iter("node"))
bounds = lambda root, lbl: next((tuple(map(int, re.findall(r"\d+", n.get("bounds", "")))) for n in root.iter("node") if lbl in (n.get("text"), n.get("content-desc"))), None)
hidden_under_dock = lambda row, dock: row[3] > dock[1]
swipe_up = lambda: (adb("shell", "input", "swipe", "540", "1700", "540", "500", "300"), time.sleep(1))

def anr_wait_button(root):
    if not has_anr(root): return None
    return next((((l + r) // 2, (t + b) // 2) for n in root.iter("node") if n.get("text") == "Wait" for l, t, r, b in [map(int, re.findall(r"\d+", n.get("bounds", "")))]), None)

def fresh_hierarchy():
    adb("shell", "rm", "-f", "/sdcard/sitara-window.xml"); adb("shell", "uiautomator", "dump", "/sdcard/sitara-window.xml"); return adb("shell", "cat", "/sdcard/sitara-window.xml")

def _try_dismiss_anr():
    try: root = ET.fromstring(h := fresh_hierarchy())
    except (subprocess.CalledProcessError, subprocess.TimeoutExpired, ET.ParseError): return None, None
    if w := anr_wait_button(root): adb("shell", "input", "tap", str(w[0]), str(w[1]))
    return h, root

def wait_for_screen(screen, expected, timeout=30):
    deadline = time.monotonic() + timeout
    while True:
        h, root = _try_dismiss_anr()
        if root is not None and not has_anr(root):
            labels = [n.get(k, "") for n in root.iter("node") for k in ("text", "content-desc")]
            if f"Device capture: {screen}" in labels and any(expected in lbl for lbl in labels): return h
        if time.monotonic() >= deadline: raise RuntimeError(f"The {screen} screen did not become ready")
        time.sleep(0.5)

def check_local_index(root):
    rows = [n.get("content-desc") for n in root.iter("node")]
    for r in ("Saffron Morning by Tara Lane", "Second Light by Tara Lane", "field recording 03 by Unknown artist"):
        if (found := rows.count(r)) != 1: raise RuntimeError(f"{r} is listed {found} times on On this phone, not once")

def scroll_to_end(screen):
    for _ in range(14):
        swipe_up()
        try: wait_for_screen(screen, LAST_SETTINGS_ROW, timeout=2); break
        except RuntimeError: pass
    swipe_up(); return wait_for_screen(screen, LAST_SETTINGS_ROW)

def type_then_close_keyboard(screen, hierarchy, while_typing):
    for n in ET.fromstring(hierarchy).iter("node"):
        if n.get("class") == "android.widget.EditText": l, t, r, b = map(int, re.findall(r"\d+", n.get("bounds", ""))); adb("shell", "input", "tap", str((l + r) // 2), str((t + b) // 2)); break
    else: raise RuntimeError("No search field on the search screen")
    time.sleep(1.5); adb("shell", "input", "text", "night"); time.sleep(1.5); while_typing(); adb("shell", "input", "keyevent", "4"); time.sleep(2); return wait_for_screen(screen, "Songs")

def launch_and_wait(screen, expected, dark, timeout):
    for attempt in range(2):
        adb("shell", "am", "force-stop", "app.sitara.music")
        adb("shell", "am", "start", "-W", "-n", ACTIVITY, "--es", "screen", screen, "--ez", "dark", str(dark).lower(), "--ez", "reduced", "false")
        try: return wait_for_screen(screen, expected, timeout)
        except RuntimeError:
            if attempt == 1: raise

def save(name, hierarchy):
    marker = next(n.get("content-desc") for n in ET.fromstring(hierarchy).iter("node") if n.get("content-desc", "").startswith("Device capture: "))
    for _ in range(3):
        png = adb("exec-out", "screencap", "-p", binary=True)
        if not png.startswith(b"\x89PNG\r\n\x1a\n"): raise RuntimeError("adb did not return a PNG")
        h, root = _try_dismiss_anr()
        if root is not None and not has_anr(root) and any(n.get("content-desc") == marker for n in root.iter("node")):
            (OUTPUT / f"{name}.png").write_bytes(png); (OUTPUT / f"{name}.xml").write_text(h); return
        time.sleep(0.5)
    raise RuntimeError(f"Could not capture unobstructed {name}")

def capture_bangla():
    if not BANGLA_SCREENS: return
    adb("shell", "cmd", "locale", "set-app-locales", "app.sitara.music", "--locales", "bn"); time.sleep(2)
    try:
        for scr, exp in BANGLA_SCREENS.items(): h = launch_and_wait(scr, exp, True, 30); time.sleep(1); save(f"{scr}_bn_dark", h)
    finally: adb("shell", "cmd", "locale", "set-app-locales", "app.sitara.music", "--locales", "")

def main():
    OUTPUT.mkdir(parents=True, exist_ok=True); timeout, buttons = 90, False
    try:
        for th, s, nav in [(th, s, "") for th in ("dark", "light") for s in SCREENS] + [(th, s, "_buttons") for th in ("dark", "light") for s in ("settings", "search") if s in SCREENS]:
            if nav and not buttons: adb("shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.systemui.navbar.threebutton"); time.sleep(3); buttons = True
            name, h = f"{s}{nav}_{th}", launch_and_wait(s, SCREENS[s], th == "dark", timeout); timeout = 30; time.sleep(1)
            if s == "search": h = type_then_close_keyboard(s, h, lambda: save(f"search_typing{nav}_{th}", h))
            if s == "settings": h = scroll_to_end(s)
            save(name, h)
            if s == "phone": check_local_index(ET.fromstring(h))
            if s == "settings":
                row, dock = bounds(ET.fromstring(h), LAST_SETTINGS_ROW), bounds(ET.fromstring(h), "Open player"); print(f"{name}: last row {row}, mini player {dock}")
                if row is None or dock is None or hidden_under_dock(row, dock): raise RuntimeError(f"The last Settings row is not clear of the mini player ({name})")
        capture_bangla()
    finally: (OUTPUT / "logcat.txt").write_bytes(adb("logcat", "-d", "-v", "brief", binary=True))

if __name__ == "__main__": main()
