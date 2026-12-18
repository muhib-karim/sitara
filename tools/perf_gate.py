import json, math, os, re, statistics, subprocess, sys, time
from pathlib import Path

STARTS, MIN_FRAMES, FRAME_ATTEMPTS = 5, 20, 3
ENVIRONMENT_FIELDS = ("api", "device", "fingerprint", "abi", "size", "density", "airplane_mode", "renderer", "variant")
KEYS = ("cold_start_ms", "home_frame_p90_ms", "library_frame_p90_ms")

adb = lambda *a: subprocess.run(["adb", "shell", *a], check=True, capture_output=True, text=True).stdout
_re = lambda p, s, c=int, fl=0: c(m[1]) if (m := re.search(p, s, fl)) else None
total_time_ms = lambda out: _re(r"TotalTime:\s*(\d+)", out) if re.search(r"^Status:\s*ok\s*$", out, re.M) and re.search(r"^LaunchState:\s*COLD\s*$", out, re.M) else None
janky_percent = lambda g: _re(r"Janky frames:\s*\d+\s*\(([\d.]+)%\)", g, float)
total_frames = lambda g: _re(r"Total frames rendered:\s*(\d+)", g)
frame_percentile_ms = lambda g, p: _re(rf"^\s*{p}th percentile:\s*(\d+)ms", g, int, re.M)
renderer_info = lambda sf: _re(r"^\s*GLES:\s*(.+)$", sf, str.strip, re.M)
positive = lambda v: isinstance(v, (int, float)) and not isinstance(v, bool) and math.isfinite(v) and v > 0
complete_environment = lambda v: isinstance(v, dict) and all(isinstance(v.get(k), str) and v[k].strip() for k in ENVIRONMENT_FIELDS)

def scroll_payload(output: str) -> dict | None:
    if not re.search(r"OK \(1 test\)", output) or "FAILURES!!!" in output: return None
    ms = re.findall(r"^INSTRUMENTATION_STATUS: sitara_scroll=(.+)$", output, re.M)
    try: p = json.loads(ms[0]) if len(ms) == 1 else None
    except (ValueError, TypeError): return None
    return p if isinstance(p, dict) and p.get("screen") in ("home", "library") and isinstance(p.get("gfxinfo"), str) else None

def measure(package: str, activity: str, out: str) -> None:
    starts, launches, scrolls = [], [], {}
    for _ in range(STARTS):
        adb("am", "force-stop", package); time.sleep(1)
        raw = adb("am", "start", "-W", "-n", f"{package}/{activity}"); launches.append(raw)
        if positive(v := total_time_ms(raw)): starts.append(v)
        time.sleep(2)
    for scr in ("home", "library"):
        passes = []
        for att in range(1, FRAME_ATTEMPTS + 1):
            o = adb("am", "instrument", "-w", "-e", "class", "app.sitara.music.benchmark.ScrollJourney", "-e", "screen", scr, f"{package}.benchmark/androidx.test.runner.AndroidJUnitRunner")
            pl = scroll_payload(o) or {}; gf = pl.get("gfxinfo", ""); cnt = total_frames(gf); ok = cnt is not None and cnt >= MIN_FRAMES
            m = {"screen": pl.get("screen"), "scroll_movements": pl.get("scroll_movements"), "frames": cnt, "frame_attempts": att,
                 "frame_p50_ms": frame_percentile_ms(gf, 50) if ok else None, "frame_p90_ms": frame_percentile_ms(gf, 90) if ok else None, "janky_frames_percent": janky_percent(gf) if ok else None}
            passes.append({"instrumentation": o, **m})
            if ok: break
            print(f"{scr} scroll pass {att}: {cnt} frames; fewer than {MIN_FRAMES}", file=sys.stderr)
        scrolls[scr] = {**m, "passes": passes}
    env = {k: adb(*cmd).strip() for k, cmd in (("api", ("getprop", "ro.build.version.sdk")), ("device", ("getprop", "ro.product.model")), ("fingerprint", ("getprop", "ro.build.fingerprint")), ("abi", ("getprop", "ro.product.cpu.abi")), ("size", ("wm", "size")), ("density", ("wm", "density")), ("airplane_mode", ("settings", "get", "global", "airplane_mode_on")))}
    env.update(renderer=renderer_info(adb("dumpsys", "SurfaceFlinger")), variant="benchmark-minified")
    res = {"schema": 2, "cold_start_ms": statistics.median(starts) if starts else None, "cold_starts": starts, "launch_output": launches, "scrolls": scrolls, "run_id": os.environ.get("GITHUB_RUN_ID"), "revision": os.environ.get("GITHUB_SHA"), "environment": env}
    Path(out).parent.mkdir(parents=True, exist_ok=True); Path(out).write_text(json.dumps(res, indent=2, allow_nan=False), encoding="utf-8"); print(json.dumps(res))

def check(result: dict, thresholds: dict, *, require_calibration: bool = True) -> list[str]:
    if not isinstance(result, dict): return ["metrics: expected an object"]
    if not isinstance(thresholds, dict) or any(not positive(thresholds.get(k)) for k in KEYS): return ["thresholds: three calibrated positive limits required"]
    probs = []
    if require_calibration:
        cal = thresholds.get("calibration")
        if not isinstance(cal, dict): return ["thresholds: complete calibration provenance required"]
        ids, smp = cal.get("run_ids"), cal.get("samples")
        ok_id = isinstance(ids, list) and len(ids) == 3 and all(isinstance(v, str) and v for v in ids) and len(set(ids)) == 3
        ok_sm = isinstance(smp, dict) and all(isinstance(smp.get(k), list) and len(smp[k]) == 3 and all(positive(v) for v in smp[k]) for k in KEYS)
        if not ok_id or not ok_sm or not isinstance(cal.get("revision"), str) or not cal["revision"] or not complete_environment(cal.get("environment")): return ["thresholds: complete calibration provenance required"]
        if not complete_environment(result.get("environment")): probs.append("environment: missing or incomplete; recalibration required")
        elif result["environment"] != cal["environment"]: probs.append("environment: differs from calibration; recalibration required")
    elif not complete_environment(result.get("environment")): probs.append("environment: missing or incomplete; measurement must be repeated")
    st, v = result.get("cold_starts", []), result.get("cold_start_ms")
    if not isinstance(st, list) or len(st) != STARTS or not all(positive(x) for x in st): probs.append("cold_starts: five valid cold launches required")
    if not positive(v): probs.append("cold_start_ms: not measured")
    elif isinstance(st, list) and len(st) == STARTS and all(positive(x) for x in st) and v != statistics.median(st): probs.append("cold_start_ms: does not match launch samples")
    elif v > thresholds["cold_start_ms"]: probs.append(f"cold_start_ms: {v} is over {thresholds['cold_start_ms']}")
    scrolls = result.get("scrolls") if isinstance(result.get("scrolls"), dict) else {}
    for scr in ("home", "library"):
        m = scrolls.get(scr) if isinstance(scrolls.get(scr), dict) else {}
        if m.get("screen") != scr: probs.append(f"{scr}: destination not verified")
        if type(m.get("frames")) is not int or m["frames"] < MIN_FRAMES: probs.append(f"{scr}: insufficient frames")
        if type(m.get("scroll_movements")) is not int or m["scroll_movements"] <= 0: probs.append(f"{scr}: no scrolling observed")
        sv, lim = m.get("frame_p90_ms"), thresholds[f"{scr}_frame_p90_ms"]
        if not positive(sv): probs.append(f"{scr}: frame time not measured")
        elif sv > lim: probs.append(f"{scr}: frame time {sv} is over {lim}")
    return probs

def calibrate(runs: list[dict]) -> dict:
    if len(runs) != 3 or any(not isinstance(r, dict) for r in runs): raise ValueError("exactly three measurement objects required")
    ids = [r.get("run_id") for r in runs]
    if any(not isinstance(v, str) or not v for v in ids) or len(set(ids)) != 3: raise ValueError("three distinct CI run IDs required")
    if not runs[0].get("revision") or any(r.get("revision") != runs[0]["revision"] for r in runs): raise ValueError("calibration runs must use the same revision")
    if not complete_environment(runs[0].get("environment")) or any(r.get("environment") != runs[0]["environment"] for r in runs): raise ValueError("calibration environments differ")
    for r in runs:
        if p := check(r, dict.fromkeys(KEYS, sys.float_info.max), require_calibration=False): raise ValueError("invalid calibration sample: " + "; ".join(p))
    smp = {"cold_start_ms": [r["cold_start_ms"] for r in runs], **{f"{s}_frame_p90_ms": [r["scrolls"][s]["frame_p90_ms"] for r in runs] for s in ("home", "library")}}
    return {"comment": "Three comparable CI runs; worst measurement plus 30 percent headroom, rounded up.", "calibration": {"run_ids": ids, "revision": runs[0]["revision"], "environment": runs[0]["environment"], "samples": smp}, **{k: math.ceil(max(vals) * 1.3) for k, vals in smp.items()}}

def profile_coverage(source: str, mapping: str, actual: str) -> dict:
    rules = [l.strip() for l in source.splitlines() if l.strip() and not l.startswith("#")]
    if not rules or any("*" in r or "?" in r for r in rules): raise ValueError("a nonempty recorded profile without handwritten wildcards is required")
    if any(re.search(r"Lapp/sitara/music/(Benchmark|DemoPlayer|Sample|source/fake/)", r) for r in rules): raise ValueError("fixture rules must not enter the release source profile")
    classes, methods, cur = {}, {}, None
    for l in mapping.splitlines():
        if d := re.fullmatch(r"(\S+) -> (\S+):", l): cur = d[1]; classes[cur] = d[2]
        elif cur and (m := re.fullmatch(r"\s+(?:\d+:\d+:)?\S+\s+([^ (]+)\([^)]*\)(?::\d+(?::\d+)?)? -> (\S+)", l)):
            o, n = m[1].rsplit(".", 1) if "." in m[1] else (cur, m[1]); methods.setdefault((o, n), set()).add((classes[cur], m[2]))
    act, rep = actual.splitlines(), {}
    for j, (ow, me) in {"startup": ("app.sitara.music.MainActivity", "onCreate"), "home": ("app.sitara.music.feature.home.HomeScreenKt", "HomeScreen"), "library": ("app.sitara.music.feature.library.LibraryScreenKt", "LibraryScreen")}.items():
        rec = [r for r in rules if r.lstrip("HSP").startswith("L" + ow.replace(".", "/") + ";->" + me + "(")]
        if not rec: raise ValueError(f"{j}: representative method missing from recorded source profile")
        ret = [r for r in act if any(r.lstrip("HSP").startswith("L" + ro.replace(".", "/") + ";->" + n + "(") for ro, n in methods.get((ow, me), set()))]
        if not ret: raise ValueError(f"{j}: recorded method missing from packaged release profile")
        rep[j] = {"source_rules": rec, "release_rules": ret}
    return rep

if __name__ == "__main__":
    try:
        cmd = sys.argv[1]
        if cmd == "measure": measure(sys.argv[2], sys.argv[3], sys.argv[4])
        elif cmd == "calibrate": Path(sys.argv[5]).write_text(json.dumps(calibrate([json.loads(Path(p).read_text(encoding="utf-8")) for p in sys.argv[2:5]]), indent=2) + "\n", encoding="utf-8")
        elif cmd == "profile": Path(sys.argv[5]).write_text(json.dumps(profile_coverage(*(Path(p).read_text(encoding="utf-8") for p in sys.argv[2:5])), indent=2) + "\n", encoding="utf-8"); print("recorded startup/Home/Library methods retained in packaged release profile")
        elif cmd in ("check", "validate"):
            lims = json.loads(Path(sys.argv[3]).read_text(encoding="utf-8")) if cmd == "check" else dict.fromkeys(KEYS, sys.float_info.max)
            if found := check(json.loads(Path(sys.argv[2]).read_text(encoding="utf-8")), lims, require_calibration=cmd == "check"): sys.exit("performance gate failed: " + "; ".join(found))
            print("performance gate passed" if cmd == "check" else "measurement complete and valid; thresholds not checked")
        else: sys.exit("usage: perf_gate.py measure|check|validate|calibrate|profile ...")
    except (IndexError, ValueError, OSError, TypeError) as error: sys.exit(f"performance gate failed: {error}")
