import math, re, sys

def check(text: str) -> list[str]:
    problems = []
    for side, exp in (("INTRO", 0), ("OUTRO", 4000)):
        if not (m := re.search(rf"AUTOMIX CHECK {side} bpm=([0-9.]+)([^\n]*)", text)): problems.append(f"{side}: no tempo found"); continue
        if abs(float(m[1]) - 126.0) > 126.0 * 0.02: problems.append(f"{side}: {m[1]} BPM, expected 126")
        f = dict(re.findall(r"(confidence|start|end|downbeat)=(-?[0-9.]+)", m[2]))
        if set(f) != {"confidence", "start", "end", "downbeat"}: problems.append(f"{side}: missing timestamp or confidence evidence"); continue
        c, s, e, b = (float(f[k]) for k in ("confidence", "start", "end", "downbeat"))
        if not 0.3 <= c <= 1: problems.append(f"{side}: insufficient confidence")
        if abs(s - exp) > 50 or abs(e - (exp + 30000)) > 100: problems.append(f"{side}: decoded region has wrong timestamps")
        if not s <= b <= e: problems.append(f"{side}: beat is outside decoded region")
    t = re.search(r"AUTOMIX TRANSPORT samples=(\d+) max_phase_error=([0-9.]+) readiness=(\w+)", text)
    if not t: problems.append("transport: missing alignment evidence")
    elif int(t[1]) < 50 or not math.isfinite(float(t[2])) or float(t[2]) > 0.10 or t[3] != "ready": problems.append("transport: insufficient ready samples or beat alignment exceeded 0.10 beats")
    return problems

if __name__ == "__main__":
    try: text = open(sys.argv[1], encoding="utf-8").read()
    except (OSError, IndexError) as error: sys.exit(f"automix check: no result ({error})")
    if found := check(text): sys.exit("automix check failed: " + "; ".join(found))
    print("automix check passed")
