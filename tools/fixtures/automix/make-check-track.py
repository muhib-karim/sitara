import numpy as np, wave, sys
sr, bpm, secs, rng = 22050, 126.0, 34.0, np.random.default_rng(5)
n, beat, t, i = int(sr * secs), 60 / 126.0, 0.4, 0; x = np.zeros(n)
def add(s, sig): idx = int(s * sr); e = min(n, idx + len(sig)); x[idx:e] += sig[:e - idx]
while t < secs - 0.3:
    tt, ht = np.arange(int(0.15 * sr)) / sr, np.arange(int(0.04 * sr)) / sr
    if i % 4 in (0, 2): add(t, (1.0 if i % 4 == 0 else 0.6) * np.exp(-tt * 30) * np.sin(2 * np.pi * (50 + 80 * np.exp(-tt * 40)) * tt))
    if i % 4 == 0: b = np.arange(int(beat * 3.6 * sr)) / sr; add(t, 0.25 * np.exp(-b * 2) * np.sin(2 * np.pi * [55, 65.4, 49, 73.4][(i // 4) % 4] * b))
    if i % 4 in (1, 3): add(t, 0.5 * np.exp(-tt[:int(0.12 * sr)] * 35) * rng.uniform(-1, 1, int(0.12 * sr)))
    h = np.diff(rng.uniform(-1, 1, int(0.04 * sr) + 1)) * np.exp(-ht * 120); add(t, 0.15 * h); add(t + beat / 2, 0.1 * h); i += 1; t += beat
x = (x + rng.uniform(-1, 1, n) * 0.01); x = x / np.max(np.abs(x)) * 0.8
with wave.open(sys.argv[1], "wb") as w: w.setnchannels(1); w.setsampwidth(2); w.setframerate(sr); w.writeframes((x * 32767).astype("<i2").tobytes())
