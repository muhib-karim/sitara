"""API 34 performance evidence from cold MainActivity launches and seeded production Home/Library scrolls.

    perf_gate.py measure <package> <activity> <out.json>   requires the benchmark APK and test driver
    perf_gate.py validate <out.json>                     checks completeness without regression ceilings
    perf_gate.py check <out.json> <thresholds.json>       checks completeness and calibrated ceilings
    perf_gate.py calibrate <run1.json> <run2.json> <run3.json> <thresholds.json>
    perf_gate.py profile <recorded.txt> <release-mapping.txt> <decoded-release.txt> <report.json>
"""
import json
import math
import os
from pathlib import Path
import re
import statistics
import subprocess
import sys
import time

STARTS = 5
# A scroll pass that drew fewer frames than this is not a measurement. With zero frames, dumpsys gfxinfo
# still prints every percentile as its top histogram bucket (4950ms) and "Janky frames: 0 (0.00%)", which
# read as a 5-second frame time; the emulator's display surface can lose its GL context and draw nothing.
MIN_FRAMES = 20
FRAME_ATTEMPTS = 3
ENVIRONMENT_FIELDS = ("api", "device", "fingerprint", "abi", "size", "density", "airplane_mode", "renderer", "variant")


def adb(*args: str) -> str:
    return subprocess.run(["adb", "shell", *args], check=True, capture_output=True, text=True).stdout


def total_time_ms(am_output: str) -> int | None:
    """TotalTime from `am start -W`, the time to the first frame of a cold start."""
    if not re.search(r"^Status:\s*ok\s*$", am_output, re.MULTILINE) or not re.search(r"^LaunchState:\s*COLD\s*$", am_output, re.MULTILINE):
        return None
    match = re.search(r"TotalTime:\s*(\d+)", am_output)
    return int(match.group(1)) if match else None


def janky_percent(gfxinfo: str) -> float | None:
    """The share of janky frames dumpsys gfxinfo reports since the last reset (recorded; on a software-rendered
    emulator every frame misses the 16 ms budget, so it is not a gate there)."""
    match = re.search(r"Janky frames:\s*\d+\s*\(([\d.]+)%\)", gfxinfo)
    return float(match.group(1)) if match else None


def total_frames(gfxinfo: str) -> int | None:
    """Total frames rendered since the last gfxinfo reset."""
    match = re.search(r"Total frames rendered:\s*(\d+)", gfxinfo)
    return int(match.group(1)) if match else None


def frame_percentile_ms(gfxinfo: str, percentile: int) -> int | None:
    """A frame-time percentile (50, 90, 95, 99) from dumpsys gfxinfo, in milliseconds."""
    match = re.search(rf"^\s*{percentile}th percentile:\s*(\d+)ms", gfxinfo, re.MULTILINE)
    return int(match.group(1)) if match else None


def scroll_payload(output: str) -> dict | None:
    """Read only a successful, single-test UI Automator measurement."""
    if not re.search(r"OK \(1 test\)", output) or "FAILURES!!!" in output:
        return None
    matches = re.findall(r"^INSTRUMENTATION_STATUS: sitara_scroll=(.+)$", output, re.MULTILINE)
    if len(matches) != 1:
        return None
    try:
        payload = json.loads(matches[0])
    except (ValueError, TypeError):
        return None
    if not isinstance(payload, dict) or payload.get("screen") not in ("home", "library") or not isinstance(payload.get("gfxinfo"), str):
        return None
    return payload


def renderer_info(surfaceflinger: str) -> str | None:
    """Record the renderer Android actually reports, so image/emulator GPU changes require recalibration."""
    match = re.search(r"^\s*GLES:\s*(.+)$", surfaceflinger, re.MULTILINE)
    return match[1].strip() if match else None


def measure(package: str, activity: str, out: str) -> None:
    starts, launches = [], []
    for _ in range(STARTS):
        adb("am", "force-stop", package)
        time.sleep(1)
        raw = adb("am", "start", "-W", "-n", f"{package}/{activity}")
        launches.append(raw)
        value = total_time_ms(raw)
        if positive(value):
            starts.append(value)
        time.sleep(2)
    scrolls = {}
    for screen in ("home", "library"):
        passes = []
        for attempt in range(1, FRAME_ATTEMPTS + 1):
            # A test-only, minified fixture activity renders the production Home/Library components.
            # Visible text anchors must move vertically inside the destination; attempted input alone is not evidence.
            output = adb("am", "instrument", "-w", "-e", "class", "app.sitara.music.benchmark.ScrollJourney", "-e", "screen", screen,
                         f"{package}.benchmark/androidx.test.runner.AndroidJUnitRunner")
            payload = scroll_payload(output) or {}
            frames = payload.get("gfxinfo", "")
            count = total_frames(frames)
            enough = count is not None and count >= MIN_FRAMES
            measured = {
                "screen": payload.get("screen"), "scroll_movements": payload.get("scroll_movements"),
                "frames": count, "frame_attempts": attempt,
                "frame_p50_ms": frame_percentile_ms(frames, 50) if enough else None,
                "frame_p90_ms": frame_percentile_ms(frames, 90) if enough else None,
                "janky_frames_percent": janky_percent(frames) if enough else None,
            }
            passes.append({"instrumentation": output, **measured})
            if enough:
                break
            print(f"{screen} scroll pass {attempt}: {count} frames; fewer than {MIN_FRAMES}", file=sys.stderr)
        scrolls[screen] = {**measured, "passes": passes}
    result = {
        "schema": 2, "cold_start_ms": statistics.median(starts) if starts else None,
        "cold_starts": starts, "launch_output": launches, "scrolls": scrolls,
        "run_id": os.environ.get("GITHUB_RUN_ID"), "revision": os.environ.get("GITHUB_SHA"),
        "environment": {
            "api": adb("getprop", "ro.build.version.sdk").strip(),
            "device": adb("getprop", "ro.product.model").strip(),
            "fingerprint": adb("getprop", "ro.build.fingerprint").strip(),
            "abi": adb("getprop", "ro.product.cpu.abi").strip(),
            "size": adb("wm", "size").strip(), "density": adb("wm", "density").strip(),
            "airplane_mode": adb("settings", "get", "global", "airplane_mode_on").strip(),
            "renderer": renderer_info(adb("dumpsys", "SurfaceFlinger")), "variant": "benchmark-minified",
        },
    }
    Path(out).parent.mkdir(parents=True, exist_ok=True)
    Path(out).write_text(json.dumps(result, indent=2, allow_nan=False), encoding="utf-8")
    print(json.dumps(result))


def positive(value) -> bool:
    return isinstance(value, (int, float)) and not isinstance(value, bool) and math.isfinite(value) and value > 0


def complete_environment(value) -> bool:
    return isinstance(value, dict) and all(isinstance(value.get(key), str) and value[key].strip() for key in ENVIRONMENT_FIELDS)


def check(result: dict, thresholds: dict, *, require_calibration: bool = True) -> list[str]:
    problems = []
    if not isinstance(result, dict):
        return ["metrics: expected an object"]
    keys = ("cold_start_ms", "home_frame_p90_ms", "library_frame_p90_ms")
    if not isinstance(thresholds, dict) or any(not positive(thresholds.get(key)) for key in keys):
        return ["thresholds: three calibrated positive limits required"]
    if require_calibration:
        calibration = thresholds.get("calibration")
        if not isinstance(calibration, dict):
            return ["thresholds: complete calibration provenance required"]
        ids, samples = calibration.get("run_ids"), calibration.get("samples")
        valid_ids = isinstance(ids, list) and len(ids) == 3 and all(isinstance(value, str) and value for value in ids) and len(set(ids)) == 3
        valid_samples = isinstance(samples, dict) and all(
            isinstance(samples.get(key), list) and len(samples[key]) == 3 and all(positive(value) for value in samples[key]) for key in keys)
        if not valid_ids or not valid_samples or not isinstance(calibration.get("revision"), str) or not calibration["revision"] or not complete_environment(calibration.get("environment")):
            return ["thresholds: complete calibration provenance required"]
        if not complete_environment(result.get("environment")):
            problems.append("environment: missing or incomplete; recalibration required")
        elif result["environment"] != calibration["environment"]:
            problems.append("environment: differs from calibration; recalibration required")
    elif not complete_environment(result.get("environment")):
        problems.append("environment: missing or incomplete; measurement must be repeated")
    starts = result.get("cold_starts", [])
    if not isinstance(starts, list) or len(starts) != STARTS or not all(positive(value) for value in starts):
        problems.append("cold_starts: five valid cold launches required")
    value = result.get("cold_start_ms")
    if not positive(value):
        problems.append("cold_start_ms: not measured")
    elif isinstance(starts, list) and len(starts) == STARTS and all(positive(v) for v in starts) and value != statistics.median(starts):
        problems.append("cold_start_ms: does not match launch samples")
    elif value > thresholds["cold_start_ms"]:
        problems.append(f"cold_start_ms: {value} is over {thresholds['cold_start_ms']}")
    scrolls = result.get("scrolls", {})
    if not isinstance(scrolls, dict):
        scrolls = {}
    for screen in ("home", "library"):
        measured = scrolls.get(screen, {})
        if not isinstance(measured, dict):
            measured = {}
        if measured.get("screen") != screen:
            problems.append(f"{screen}: destination not verified")
        if type(measured.get("frames")) is not int or measured["frames"] < MIN_FRAMES:
            problems.append(f"{screen}: insufficient frames")
        if type(measured.get("scroll_movements")) is not int or measured["scroll_movements"] <= 0:
            problems.append(f"{screen}: no scrolling observed")
        value = measured.get("frame_p90_ms")
        limit = thresholds[f"{screen}_frame_p90_ms"]
        if not positive(value):
            problems.append(f"{screen}: frame time not measured")
        elif value > limit:
            problems.append(f"{screen}: frame time {value} is over {limit}")
    return problems


def calibrate(runs: list[dict]) -> dict:
    """Use the worst of three comparable CI runs plus 30 percent, rounded up."""
    if len(runs) != 3 or any(not isinstance(run, dict) for run in runs):
        raise ValueError("exactly three measurement objects required")
    ids = [run.get("run_id") for run in runs]
    if any(not isinstance(value, str) or not value for value in ids) or len(set(ids)) != 3:
        raise ValueError("three distinct CI run IDs required")
    if not runs[0].get("revision") or any(run.get("revision") != runs[0]["revision"] for run in runs):
        raise ValueError("calibration runs must use the same revision")
    if not complete_environment(runs[0].get("environment")) or any(run.get("environment") != runs[0]["environment"] for run in runs):
        raise ValueError("calibration environments differ")
    keys = ("cold_start_ms", "home_frame_p90_ms", "library_frame_p90_ms")
    for run in runs:
        problems = check(run, dict.fromkeys(keys, sys.float_info.max), require_calibration=False)
        if problems:
            raise ValueError("invalid calibration sample: " + "; ".join(problems))
    samples = {
        "cold_start_ms": [run["cold_start_ms"] for run in runs],
        **{f"{screen}_frame_p90_ms": [run["scrolls"][screen]["frame_p90_ms"] for run in runs] for screen in ("home", "library")},
    }
    return {
        "comment": "Three comparable CI runs; worst measurement plus 30 percent headroom, rounded up.",
        "calibration": {"run_ids": ids, "revision": runs[0]["revision"], "environment": runs[0]["environment"], "samples": samples},
        **{key: math.ceil(max(values) * 1.3) for key, values in samples.items()},
    }


def profile_coverage(source: str, mapping: str, actual: str) -> dict:
    """Verify recorded production methods against an official profgen dump of the packaged APK profile.

    Release R8 may change descriptors. Match its original method identity to the residual owner/name,
    then require an actual decoded binary-profile method, rather than merely a rewritten text rule.
    """
    rules = [line.strip() for line in source.splitlines() if line.strip() and not line.startswith("#")]
    if not rules or any("*" in rule or "?" in rule for rule in rules):
        raise ValueError("a nonempty recorded profile without handwritten wildcards is required")
    if any(re.search(r"Lapp/sitara/music/(Benchmark|DemoPlayer|Sample|source/fake/)", rule) for rule in rules):
        raise ValueError("fixture rules must not enter the release source profile")
    identities = {
        "startup": ("app.sitara.music.MainActivity", "onCreate"),
        "home": ("app.sitara.music.feature.home.HomeScreenKt", "HomeScreen"),
        "library": ("app.sitara.music.feature.library.LibraryScreenKt", "LibraryScreen"),
    }
    classes, methods, current = {}, {}, None
    for line in mapping.splitlines():
        declared = re.fullmatch(r"(\S+) -> (\S+):", line)
        if declared:
            current = declared[1]
            classes[current] = declared[2]
        elif current:
            method = re.fullmatch(r"\s+(?:\d+:\d+:)?\S+\s+([^ (]+)\([^)]*\)(?::\d+(?::\d+)?)? -> (\S+)", line)
            if method:
                original = method[1]
                owner, name = original.rsplit(".", 1) if "." in original else (current, original)
                # Qualified frames also cover source methods moved/inlined into another residual owner.
                methods.setdefault((owner, name), set()).add((classes[current], method[2]))
    actual_rules = actual.splitlines()
    report = {}
    for journey, (owner, method) in identities.items():
        source_prefix = "L" + owner.replace(".", "/") + ";->" + method + "("
        recorded = [rule for rule in rules if rule.lstrip("HSP").startswith(source_prefix)]
        if not recorded:
            raise ValueError(f"{journey}: representative method missing from recorded source profile")
        residual_methods = methods.get((owner, method), set())
        prefixes = ["L" + residual_owner.replace(".", "/") + ";->" + name + "(" for residual_owner, name in residual_methods]
        retained = [rule for rule in actual_rules if any(rule.lstrip("HSP").startswith(prefix) for prefix in prefixes)]
        if not retained:
            raise ValueError(f"{journey}: recorded method missing from packaged release profile")
        report[journey] = {"source_rules": recorded, "release_rules": retained}
    return report


if __name__ == "__main__":
    try:
        command = sys.argv[1]
        if command == "measure":
            measure(sys.argv[2], sys.argv[3], sys.argv[4])
        elif command == "calibrate":
            runs = [json.loads(Path(path).read_text(encoding="utf-8")) for path in sys.argv[2:5]]
            limits = calibrate(runs)
            Path(sys.argv[5]).write_text(json.dumps(limits, indent=2) + "\n", encoding="utf-8")
        elif command == "profile":
            report = profile_coverage(*(Path(path).read_text(encoding="utf-8") for path in sys.argv[2:5]))
            Path(sys.argv[5]).write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
            print("recorded startup/Home/Library methods retained in packaged release profile")
        elif command in ("check", "validate"):
            measured = json.loads(Path(sys.argv[2]).read_text(encoding="utf-8"))
            limits = json.loads(Path(sys.argv[3]).read_text(encoding="utf-8")) if command == "check" else dict.fromkeys(
                ("cold_start_ms", "home_frame_p90_ms", "library_frame_p90_ms"), sys.float_info.max)
            found = check(measured, limits, require_calibration=command == "check")
            if found:
                sys.exit("performance gate failed: " + "; ".join(found))
            print("performance gate passed" if command == "check" else "measurement complete and valid; thresholds not checked")
        else:
            sys.exit("usage: perf_gate.py measure|check|validate|calibrate|profile ...")
    except (IndexError, ValueError, OSError, TypeError) as error:
        sys.exit(f"performance gate failed: {error}")
