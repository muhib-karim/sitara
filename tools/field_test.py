#!/usr/bin/env python3
"""Sitara real-device, APK signature/reproducibility, and live native desktop audio field-test runner."""

from __future__ import annotations

import argparse
import json
import math
import os
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time
import wave
from pathlib import Path

APK_SIG_V2_ID = 0x7109871A
APK_SIG_V3_ID = 0xF05368C0
APK_SIG_V3_1_ID = 0x1B93AD61
DEPENDENCY_INFO_BLOCK_ID = 0x504B4453


def inspect_apk_signing_block(apk_path: Path) -> dict[str, object]:
    data = apk_path.read_bytes()
    magic_idx = data.rfind(b"APK Sig Block 42")
    if magic_idx < 24:
        return {"has_block": False, "block_ids": [], "has_v2_or_v3": False, "has_dependency_info": False, "size_bytes": len(data)}
    size_of_block = struct.unpack_from("<Q", data, magic_idx - 8)[0]
    block_start = magic_idx + 16 - size_of_block - 8
    pos = block_start + 8
    end = magic_idx - 8
    ids: list[int] = []
    while pos + 12 <= end:
        pair_len = struct.unpack_from("<Q", data, pos)[0]
        pair_id = struct.unpack_from("<I", data, pos + 8)[0]
        ids.append(pair_id)
        if pair_len < 4:
            break
        pos += 8 + pair_len
    return {
        "has_block": True,
        "block_ids": [f"0x{i:08x}" for i in ids],
        "has_v2_or_v3": any(i in (APK_SIG_V2_ID, APK_SIG_V3_ID, APK_SIG_V3_1_ID) for i in ids),
        "has_dependency_info": DEPENDENCY_INFO_BLOCK_ID in ids,
        "size_bytes": len(data),
    }


def write_test_wav(path: Path, seconds: float = 2.5, sample_rate: int = 48_000, freq_hz: float = 440.0) -> None:
    total = int(seconds * sample_rate)
    frames = bytearray(total * 4)
    for n in range(total):
        val = int(math.sin(2.0 * math.pi * freq_hz * n / sample_rate) * 14_000)
        struct.pack_into("<hh", frames, n * 4, val, val)
    with wave.open(str(path), "wb") as wf:
        wf.setnchannels(2)
        wf.setsampwidth(2)
        wf.setframerate(sample_rate)
        wf.writeframes(bytes(frames))


def _ipc_exchange(endpoint: str, payload: dict[str, object], is_windows: bool, expect_reply: bool = True) -> dict[str, object] | None:
    raw = (json.dumps(payload) + "\n").encode("utf-8")
    if is_windows:
        with open(endpoint, "r+b", buffering=0) as pipe:
            pipe.write(raw)
            if not expect_reply:
                return None
            for _ in range(32):
                line = pipe.readline().decode("utf-8", errors="replace").strip()
                if not line:
                    break
                obj = json.loads(line)
                if "request_id" not in payload or obj.get("request_id") == payload.get("request_id"):
                    return obj
            return None
    with socket.socket(socket.AF_UNIX, socket.SOCK_STREAM) as s:
        s.settimeout(3.0)
        s.connect(endpoint)
        s.sendall(raw)
        if not expect_reply:
            return None
        chunks = b""
        while b"\n" not in chunks:
            part = s.recv(4096)
            if not part:
                break
            chunks += part
        for line in chunks.decode("utf-8", errors="replace").splitlines():
            obj = json.loads(line)
            if "request_id" not in payload or obj.get("request_id") == payload.get("request_id"):
                return obj
    return None


def test_desktop_mpv(binary: Path, wav_path: Path, null_audio: bool, soak_sec: float) -> dict[str, object]:
    is_win = os.name == "nt"
    with tempfile.TemporaryDirectory() as tmp:
        endpoint = rf"\\.\pipe\sitara-field-{os.getpid()}" if is_win else str(Path(tmp) / "mpv.sock")
        cmd = [str(binary), "--no-config", "--idle=yes", "--no-video", "--audio-display=no", "--really-quiet", f"--input-ipc-server={endpoint}"]
        if null_audio:
            cmd.append("--ao=null")
        proc = subprocess.Popen(cmd, stdout=subprocess.DEVNULL, stderr=subprocess.PIPE)
        try:
            deadline = time.time() + 8.0
            ready = False
            while time.time() < deadline:
                if proc.poll() is not None:
                    raise RuntimeError(f"mpv exited early ({proc.returncode}): {proc.stderr.read().decode('utf-8', 'replace')}")
                try:
                    if is_win or Path(endpoint).exists():
                        _ipc_exchange(endpoint, {"command": ["get_property", "mpv-version"], "request_id": 1}, is_win)
                        ready = True
                        break
                except OSError:
                    pass
                time.sleep(0.05)
            if not ready:
                raise RuntimeError("mpv JSON-IPC endpoint did not become ready")

            af_graph = "lavfi=[equalizer=f=125:t=o:w=1:g=2,stereotools=mlev=0.8:slev=1.0]"
            _ipc_exchange(endpoint, {"command": ["set_property", "af", af_graph], "request_id": 2}, is_win)
            _ipc_exchange(endpoint, {"command": ["loadfile", str(wav_path), "replace"], "request_id": 3}, is_win)
            _ipc_exchange(endpoint, {"command": ["set_property", "pause", False], "request_id": 4}, is_win)

            duration = None
            time_pos = None
            for attempt in range(30):
                time.sleep(0.1)
                dur_res = _ipc_exchange(endpoint, {"command": ["get_property", "duration"], "request_id": 100 + attempt}, is_win)
                pos_res = _ipc_exchange(endpoint, {"command": ["get_property", "time-pos"], "request_id": 200 + attempt}, is_win)
                if dur_res and dur_res.get("error") == "success" and isinstance(dur_res.get("data"), (int, float)):
                    duration = float(dur_res["data"])
                if pos_res and pos_res.get("error") == "success" and isinstance(pos_res.get("data"), (int, float)):
                    time_pos = float(pos_res["data"])
                if duration and time_pos is not None:
                    break
            if not duration or duration < 1.5:
                raise RuntimeError(f"mpv failed to observe duration (got {duration})")

            if soak_sec > 0:
                time.sleep(min(soak_sec, 1.0))

            seek_res = _ipc_exchange(endpoint, {"command": ["seek", 1.0, "absolute"], "request_id": 300}, is_win)
            if not seek_res or seek_res.get("error") != "success":
                raise RuntimeError(f"mpv seek failed: {seek_res}")
            time.sleep(0.15)
            after_pos = _ipc_exchange(endpoint, {"command": ["get_property", "time-pos"], "request_id": 301}, is_win)
            _ipc_exchange(endpoint, {"command": ["stop"], "request_id": 302}, is_win)
            _ipc_exchange(endpoint, {"command": ["quit"], "request_id": 303}, is_win, expect_reply=False)
            return {
                "backend": "mpv",
                "binary": str(binary),
                "null_audio": null_audio,
                "duration_sec": round(duration, 3),
                "observed_pos_sec": round(time_pos or 0.0, 3),
                "after_seek_sec": round(float(after_pos.get("data", 0.0)), 3) if after_pos else 0.0,
                "af_graph": af_graph,
                "status": "PASS",
            }
        finally:
            if proc.poll() is None:
                proc.terminate()
                try:
                    proc.wait(timeout=3.0)
                except subprocess.TimeoutExpired:
                    proc.kill()


def test_desktop_ffmpeg(binary: Path, wav_path: Path) -> dict[str, object]:
    af = "equalizer=f=125:t=o:w=1:g=2,stereotools=mlev=0.8:slev=1.0"
    cmd = [str(binary), "-nostdin", "-v", "error", "-i", str(wav_path), "-af", af, "-f", "s16le", "-ac", "2", "-ar", "48000", "pipe:1"]
    res = subprocess.run(cmd, capture_output=True, timeout=20)
    if res.returncode != 0:
        raise RuntimeError(f"ffmpeg failed ({res.returncode}): {res.stderr.decode('utf-8', 'replace')}")
    pcm_bytes = len(res.stdout)
    expected_min = int(48_000 * 4 * 2.0)
    if pcm_bytes < expected_min:
        raise RuntimeError(f"ffmpeg produced too little PCM: {pcm_bytes} < {expected_min}")
    samples = struct.unpack("<" + "h" * min(4000, pcm_bytes // 2), res.stdout[: min(8000, pcm_bytes)])
    peak = max(abs(x) for x in samples) if samples else 0
    if peak < 100:
        raise RuntimeError(f"ffmpeg PCM output appears silent (peak={peak})")
    return {
        "backend": "ffmpeg",
        "binary": str(binary),
        "pcm_bytes": pcm_bytes,
        "peak_sample": peak,
        "af_graph": af,
        "status": "PASS",
    }


def cmd_apk_audit(args: argparse.Namespace) -> int:
    info = inspect_apk_signing_block(Path(args.apk))
    print(json.dumps(info, indent=2))
    errors = []
    if args.require_signed and not info["has_v2_or_v3"]:
        errors.append("APK missing APK Signature Scheme v2/v3 block")
    if info["has_dependency_info"]:
        errors.append("APK contains Google DEPENDENCY_INFO_BLOCK (0x504b4453), which breaks F-Droid reproducible builds")
    if errors:
        for e in errors:
            print(f"AUDIT_FAIL: {e}", file=sys.stderr)
        return 1
    print("APK_AUDIT_PASS")
    return 0


def cmd_desktop(args: argparse.Namespace) -> int:
    binary = Path(args.binary) if args.binary else None
    if binary is None:
        for name in ("mpv", "ffmpeg"):
            found = shutil.which(name)
            if found:
                binary = Path(found)
                break
    if binary is None or not binary.is_file():
        print("error: no mpv or ffmpeg binary found (pass --binary)", file=sys.stderr)
        return 1
    with tempfile.TemporaryDirectory() as tmp:
        wav = Path(tmp) / "tone.wav"
        write_test_wav(wav, seconds=max(2.5, args.soak_sec + 1.0))
        is_ffmpeg = "ffmpeg" in binary.name.lower()
        report = test_desktop_ffmpeg(binary, wav) if is_ffmpeg else test_desktop_mpv(binary, wav, args.null_audio, args.soak_sec)
    print(json.dumps(report, indent=2))
    if args.report:
        Path(args.report).write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(f"DESKTOP_FIELD_TEST_PASS ({report['backend']})")
    return 0


def cmd_android(args: argparse.Namespace) -> int:
    adb = shutil.which("adb")
    if not adb:
        print("error: adb not found on PATH", file=sys.stderr)
        return 1
    devs = subprocess.check_output([adb, "devices"], text=True).splitlines()[1:]
    attached = [d.split()[0] for d in devs if d.strip().endswith("\tdevice")]
    if not attached:
        print("error: no physical/emulated Android device attached via adb", file=sys.stderr)
        return 1
    serial = args.serial or attached[0]
    audio_dump = subprocess.check_output([adb, "-s", serial, "shell", "dumpsys", "audio"], text=True, errors="replace")
    mem_dump = subprocess.check_output([adb, "-s", serial, "shell", "dumpsys", "meminfo", "app.sitara.music"], text=True, errors="replace")
    launches = []
    for _ in range(args.cold_runs):
        subprocess.run([adb, "-s", serial, "shell", "am", "force-stop", "app.sitara.music"], check=False)
        out = subprocess.check_output([adb, "-s", serial, "shell", "am", "start", "-W", "-n", "app.sitara.music/.MainActivity"], text=True)
        for ln in out.splitlines():
            if ln.strip().startswith("TotalTime:"):
                launches.append(int(ln.split(":", 1)[1].strip()))
    report = {
        "platform": "android",
        "serial": serial,
        "cold_start_ms": launches,
        "usb_dac_connected": "USB_DEVICE" in audio_dump or "usb_headset" in audio_dump.lower(),
        "a2dp_connected": "A2DP" in audio_dump,
        "mem_total_line": next((l.strip() for l in mem_dump.splitlines() if "TOTAL PSS" in l or "TOTAL:" in l), ""),
    }
    print(json.dumps(report, indent=2))
    if args.report:
        Path(args.report).write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return 0


def cmd_ios(args: argparse.Namespace) -> int:
    if not shutil.which("xcrun"):
        print("error: xcrun is only available on macOS with Xcode", file=sys.stderr)
        return 1
    out = subprocess.check_output(["xcrun", "devicectl", "list", "devices", "--json-output", "-"], text=True)
    data = json.loads(out)
    devices = data.get("result", {}).get("devices", [])
    report = {"platform": "ios", "devices_found": len(devices), "device_names": [d.get("deviceProperties", {}).get("name") for d in devices]}
    print(json.dumps(report, indent=2))
    if args.report:
        Path(args.report).write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    return 0


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    sub = ap.add_subparsers(dest="cmd", required=True)

    p_apk = sub.add_parser("apk-audit", help="Audit APK v2/v3 signing block and F-Droid DependencyInfoBlock absence")
    p_apk.add_argument("apk")
    p_apk.add_argument("--require-signed", action="store_true")
    p_apk.set_defaults(func=cmd_apk_audit)

    p_desk = sub.add_parser("desktop", help="Run live native mpv/ffmpeg + lavfi DSP playback verification")
    p_desk.add_argument("--binary")
    p_desk.add_argument("--null-audio", action="store_true")
    p_desk.add_argument("--soak-sec", type=float, default=0.0)
    p_desk.add_argument("--report")
    p_desk.set_defaults(func=cmd_desktop)

    p_and = sub.add_parser("android", help="Run physical Android device audio/cold-start field test via adb")
    p_and.add_argument("--serial")
    p_and.add_argument("--cold-runs", type=int, default=3)
    p_and.add_argument("--report")
    p_and.set_defaults(func=cmd_android)

    p_ios = sub.add_parser("ios", help="List paired physical iOS devices via xcrun devicectl")
    p_ios.add_argument("--report")
    p_ios.set_defaults(func=cmd_ios)

    args = ap.parse_args(argv)
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
