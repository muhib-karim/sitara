"""Validate decoded region timestamps and real advancing transport alignment on the emulator."""
import math
import re
import sys


def check(text: str) -> list[str]:
    problems = []
    for side, expected_start in (("INTRO", 0), ("OUTRO", 4000)):
        match = re.search(rf"AUTOMIX CHECK {side} bpm=([0-9.]+)([^\n]*)", text)
        if not match:
            problems.append(f"{side}: no tempo found")
            continue
        if abs(float(match.group(1)) - 126.0) > 126.0 * 0.02:
            problems.append(f"{side}: {match.group(1)} BPM, expected 126")
        fields = dict(re.findall(r"(confidence|start|end|downbeat)=(-?[0-9.]+)", match.group(2)))
        if set(fields) != {"confidence", "start", "end", "downbeat"}:
            problems.append(f"{side}: missing timestamp or confidence evidence")
            continue
        confidence, start, end, beat = (float(fields[key]) for key in ("confidence", "start", "end", "downbeat"))
        if not 0.3 <= confidence <= 1:
            problems.append(f"{side}: insufficient confidence")
        if abs(start - expected_start) > 50 or abs(end - (expected_start + 30000)) > 100:
            problems.append(f"{side}: decoded region has wrong timestamps")
        if not start <= beat <= end:
            problems.append(f"{side}: beat is outside decoded region")
    transport = re.search(r"AUTOMIX TRANSPORT samples=(\d+) max_phase_error=([0-9.]+) readiness=(\w+)", text)
    if not transport:
        problems.append("transport: missing alignment evidence")
    elif int(transport.group(1)) < 50 or not math.isfinite(float(transport.group(2))) or float(transport.group(2)) > 0.10 or transport.group(3) != "ready":
        problems.append("transport: insufficient ready samples or beat alignment exceeded 0.10 beats")
    return problems


if __name__ == "__main__":
    try:
        with open(sys.argv[1], encoding="utf-8") as source:
            text = source.read()
    except (OSError, IndexError) as error:
        sys.exit(f"automix check: no result ({error})")
    found = check(text)
    if found:
        sys.exit("automix check failed: " + "; ".join(found))
    print("automix check passed")
