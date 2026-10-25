"""Performance gates for Device screens: cold start (am start -W) and the 90th percentile frame time while scrolling (dumpsys gfxinfo).

    perf_gate.py measure <package> <activity> <out.json>   runs on a connected emulator through adb
    perf_gate.py check <out.json> <thresholds.json>        fails when a median passes its threshold
"""
import json
import re
import statistics
import subprocess
import sys
import time

STARTS = 5
SWIPES = 6
# A scroll pass that drew fewer frames than this is not a measurement. With zero frames, dumpsys gfxinfo
# still prints every percentile as its top histogram bucket (4950ms) and "Janky frames: 0 (0.00%)", which
# read as a 5-second frame time; the emulator's display surface can lose its GL context and draw nothing.
MIN_FRAMES = 20
FRAME_ATTEMPTS = 3


def adb(*args: str) -> str:
    return subprocess.run(["adb", "shell", *args], check=True, capture_output=True, text=True).stdout


def total_time_ms(am_output: str) -> int | None:
    """TotalTime from `am start -W`, the time to the first frame of a cold start."""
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


def measure(package: str, activity: str, out: str) -> None:
    starts = []
    for _ in range(STARTS):
        adb("am", "force-stop", package)
        time.sleep(1)
        value = total_time_ms(adb("am", "start", "-W", "-n", f"{package}/{activity}"))
        if value is not None:
            starts.append(value)
        time.sleep(2)
    # Scroll Home with the app warm, then read the frames it drew. A pass that drew too few frames is
    # repeated (up to FRAME_ATTEMPTS); if none draws enough, the frame gate reports "not measured" and fails.
    frames, frame_count, attempts = "", None, 0
    for attempts in range(1, FRAME_ATTEMPTS + 1):
        adb("am", "start", "-n", f"{package}/{activity}")
        time.sleep(2)
        adb("dumpsys", "gfxinfo", package, "reset")
        for _ in range(SWIPES):
            adb("input", "swipe", "540", "1800", "540", "600", "300")
            time.sleep(0.6)
            adb("input", "swipe", "540", "600", "540", "1800", "300")
            time.sleep(0.6)
        frames = adb("dumpsys", "gfxinfo", package)
        frame_count = total_frames(frames)
        if frame_count is not None and frame_count >= MIN_FRAMES:
            break
        print(f"scroll pass {attempts}: {frame_count} frames rendered, fewer than {MIN_FRAMES}; not a measurement", file=sys.stderr)
    enough = frame_count is not None and frame_count >= MIN_FRAMES
    result = {
        "cold_start_ms": statistics.median(starts) if starts else None,
        "cold_starts": starts,
        "frames_rendered": frame_count,
        "frame_attempts": attempts,
        "frame_p50_ms": frame_percentile_ms(frames, 50) if enough else None,
        "frame_p90_ms": frame_percentile_ms(frames, 90) if enough else None,
        "janky_frames_percent": janky_percent(frames) if enough else None,
    }
    with open(out, "w", encoding="utf-8") as f:
        json.dump(result, f, indent=2)
    print(json.dumps(result))


def check(result: dict, thresholds: dict) -> list[str]:
    problems = []
    for key in ("cold_start_ms", "frame_p90_ms"):
        value = result.get(key)
        if value is None:
            if key == "frame_p90_ms" and "frames_rendered" in result:
                problems.append(
                    f"{key}: not measured ({result['frames_rendered']} frames rendered in "
                    f"{result.get('frame_attempts')} scroll passes, need {MIN_FRAMES})"
                )
            else:
                problems.append(f"{key}: not measured")
        elif value > thresholds[key]:
            problems.append(f"{key}: {value} is over {thresholds[key]}")
    return problems


if __name__ == "__main__":
    if sys.argv[1] == "measure":
        measure(sys.argv[2], sys.argv[3], sys.argv[4])
    else:
        with open(sys.argv[2], encoding="utf-8") as f:
            measured = json.load(f)
        with open(sys.argv[3], encoding="utf-8") as f:
            limits = json.load(f)
        found = check(measured, limits)
        if found:
            sys.exit("performance gate failed: " + "; ".join(found))
        print("performance gate passed")
