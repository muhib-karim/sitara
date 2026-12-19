#!/usr/bin/env python3
"""Bundle Homebrew mpv and all non-system dylibs cleanly for macOS app packaging."""

from __future__ import annotations

import argparse
import os
import re
import shutil
import subprocess
import sys
from pathlib import Path

SYSTEM_PREFIXES = ("/usr/lib/", "/System/Library/", "@executable_path/", "@loader_path/", "@rpath/")
OTOOL_DEP_RE = re.compile(r"^\s+([^\s]+)\s+\(compatibility version", re.MULTILINE)


def run(cmd: list[str], check: bool = True) -> subprocess.CompletedProcess[str]:
    res = subprocess.run(cmd, check=False, capture_output=True, text=True)
    if check and res.returncode != 0:
        if res.stdout:
            print(res.stdout, file=sys.stderr, end="")
        if res.stderr:
            print(res.stderr, file=sys.stderr, end="")
        raise subprocess.CalledProcessError(res.returncode, cmd, output=res.stdout, stderr=res.stderr)
    return res


def list_deps(binary: Path) -> list[str]:
    out = run(["otool", "-L", str(binary)]).stdout
    lines = out.splitlines()[1:]  # skip header line naming the binary itself
    deps = []
    for line in lines:
        m = OTOOL_DEP_RE.match(line)
        if m:
            deps.append(m.group(1))
    return deps


def fix_remaining_non_system(bin_path: Path, lib_dir: Path) -> None:
    """Recursively copy any remaining /opt/homebrew or /usr/local deps missed by dylibbundler."""
    queue = [bin_path] + sorted(lib_dir.glob("*.dylib"))
    seen: set[Path] = set()
    while queue:
        target = queue.pop(0).resolve()
        if target in seen or not target.exists():
            continue
        seen.add(target)
        for dep in list_deps(target):
            if dep.startswith(SYSTEM_PREFIXES):
                continue
            src = Path(dep)
            if not src.exists():
                raise RuntimeError(f"Unresolved non-system dylib referenced by {target.name}: {dep}")
            dst = lib_dir / src.name
            if not dst.exists():
                shutil.copy2(src, dst)
                os.chmod(dst, 0o755)
                run(["install_name_tool", "-id", f"@executable_path/../lib/{src.name}", str(dst)])
                queue.append(dst)
            run(["install_name_tool", "-change", dep, f"@executable_path/../lib/{src.name}", str(target)])


def verify_clean(bin_path: Path, lib_dir: Path) -> None:
    offenders = []
    for target in [bin_path] + sorted(lib_dir.glob("*.dylib")):
        for dep in list_deps(target):
            if not dep.startswith(SYSTEM_PREFIXES):
                offenders.append(f"{target.name} -> {dep}")
    if offenders:
        raise RuntimeError("Non-relocated dylib references remain:\n" + "\n".join(offenders))


def codesign_tree(bin_path: Path, lib_dir: Path, identity: str) -> None:
    extra = ["--options", "runtime", "--timestamp"] if identity != "-" else []
    for dylib in sorted(lib_dir.glob("*.dylib")):
        run(["codesign", "--force", "--sign", identity, *extra, str(dylib)])
    run(["codesign", "--force", "--sign", identity, *extra, str(bin_path)])


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--mpv", required=True, help="Path to source Homebrew mpv binary")
    ap.add_argument("--out", required=True, help="Output macOS resources dir (creates bin/ and lib/)")
    ap.add_argument("--sign-identity", default="-", help="Codesign identity (default: ad-hoc '-')")
    args = ap.parse_args(argv)

    src_mpv = Path(args.mpv).resolve()
    if not src_mpv.is_file():
        print(f"error: mpv binary not found: {src_mpv}", file=sys.stderr)
        return 1

    out_root = Path(args.out).resolve()
    bin_dir = out_root / "bin"
    lib_dir = out_root / "lib"
    shutil.rmtree(bin_dir, ignore_errors=True)
    shutil.rmtree(lib_dir, ignore_errors=True)
    bin_dir.mkdir(parents=True, exist_ok=True)
    lib_dir.mkdir(parents=True, exist_ok=True)

    dst_mpv = bin_dir / "mpv"
    shutil.copy2(src_mpv, dst_mpv)
    os.chmod(dst_mpv, 0o755)

    bundler_cmd = [
        "dylibbundler", "-of", "-b",
        "-x", str(dst_mpv),
        "-d", str(lib_dir),
        "-p", "@executable_path/../lib/",
    ]
    brew_lib = src_mpv.parent.parent / "lib"
    if brew_lib.is_dir():
        bundler_cmd.extend(["-s", str(brew_lib)])
    run(bundler_cmd)
    fix_remaining_non_system(dst_mpv, lib_dir)
    verify_clean(dst_mpv, lib_dir)
    codesign_tree(dst_mpv, lib_dir, args.sign_identity)
    run([str(dst_mpv), "--no-config", "--version"])
    print(f"BUNDLED_MACOS_MPV_OK: {dst_mpv} ({len(list(lib_dir.glob('*.dylib')))} dylibs, sign={args.sign_identity})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
