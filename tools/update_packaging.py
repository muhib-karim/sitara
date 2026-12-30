#!/usr/bin/env python3
"""Sync and validate multi-platform package manifests (AltStore, Homebrew, Winget, Flatpak, F-Droid, Fastlane)."""

from __future__ import annotations

import argparse
import datetime as dt
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent


def read_text(path: Path) -> str:
    return path.read_text(encoding="utf-8")


def validate_all(root: Path = ROOT) -> list[str]:
    errors: list[str] = []
    # 1. Fastlane text limits & required media
    fl = root / "fastlane/metadata/android/en-US"
    limits = [("title.txt", 30), ("short_description.txt", 80), ("full_description.txt", 4000)]
    for name, max_len in limits:
        p = fl / name
        if not p.is_file():
            errors.append(f"missing fastlane file: {p}")
        else:
            txt = read_text(p).strip()
            if not txt or len(txt) > max_len:
                errors.append(f"fastlane {name} length {len(txt)} out of range 1..{max_len}")
    changelogs = sorted((fl / "changelogs").glob("*.txt")) if (fl / "changelogs").is_dir() else []
    if not changelogs:
        errors.append("missing fastlane changelogs/*.txt")
    for ch in changelogs:
        txt = read_text(ch).strip()
        if not txt or len(txt) > 500:
            errors.append(f"fastlane changelog {ch.name} length {len(txt)} out of range 1..500")
    for req_img in ("images/icon.png", "images/featureGraphic.png"):
        p = fl / req_img
        if not p.is_file() or p.read_bytes()[:8] != b"\x89PNG\r\n\x1a\n":
            errors.append(f"invalid or missing PNG: {p}")
    for sub in ("phoneScreenshots", "tenInchScreenshots", "tvScreenshots"):
        d = fl / "images" / sub
        if not d.is_dir() or not list(d.glob("*.png")):
            errors.append(f"missing screenshots in {d}")

    # 2. JSON manifests
    versions: dict[str, str] = {}
    alt_path = root / "site/altstore.json"
    try:
        alt = json.loads(read_text(alt_path))
        v0 = alt["apps"][0]["versions"][0]
        versions["altstore"] = str(v0["version"])
        if int(v0.get("size", 0)) <= 0 or not str(v0.get("downloadURL", "")).endswith(".ipa"):
            errors.append("site/altstore.json top version missing valid size or .ipa downloadURL")
    except Exception as e:
        errors.append(f"site/altstore.json invalid: {e}")

    obt_path = root / "site/obtainium.json"
    try:
        obt = json.loads(read_text(obt_path))
        extra = json.loads(obt["additionalSettings"])
        if obt.get("id") != "app.sitara.music" or "sitara" not in obt.get("url", "") or not extra.get("apkFilterRegEx"):
            errors.append("site/obtainium.json missing required id/url/apkFilterRegEx")
    except Exception as e:
        errors.append(f"site/obtainium.json invalid: {e}")

    # 3. Homebrew Cask
    cask_path = root / "Casks/sitara.rb"
    if not cask_path.is_file():
        errors.append("missing Casks/sitara.rb")
    else:
        cask = read_text(cask_path)
        m = re.search(r'^\s*version\s+"([^"]+)"', cask, re.MULTILINE)
        if not m:
            errors.append("Casks/sitara.rb missing version")
        else:
            versions["homebrew"] = m.group(1)
        for token in ('cask "sitara"', 'app "Sitara.app"', "sha256 ", "url "):
            if token not in cask:
                errors.append(f"Casks/sitara.rb missing {token!r}")

    # 4. Winget manifests
    winget_root = root / "packaging/winget/manifests/m/MuhibKarim/Sitara"
    ver_dirs = sorted([d for d in winget_root.iterdir() if d.is_dir()]) if winget_root.is_dir() else []
    if not ver_dirs:
        errors.append("missing winget version directory")
    else:
        wd = ver_dirs[-1]
        versions["winget"] = wd.name
        for suffix in (".yaml", ".locale.en-US.yaml", ".installer.yaml"):
            p = wd / f"MuhibKarim.Sitara{suffix}"
            if not p.is_file():
                errors.append(f"missing winget manifest: {p}")
            else:
                txt = read_text(p)
                if f"PackageVersion: {wd.name}" not in txt or "ManifestVersion: 1.9.0" not in txt:
                    errors.append(f"winget manifest {p.name} version/schema mismatch")
        inst = wd / "MuhibKarim.Sitara.installer.yaml"
        if inst.is_file():
            itxt = read_text(inst)
            for key in ("InstallerType: msi", "UpgradeBehavior: install", "ProductCode:", "InstallerSha256:"):
                if key not in itxt:
                    errors.append(f"winget installer missing {key}")

    # 5. Flatpak / AppStream / desktop entry
    fp_dir = root / "packaging/flatpak"
    meta_path = fp_dir / "app.sitara.music.metainfo.xml"
    try:
        tree = ET.parse(meta_path)
        xml_root = tree.getroot()
        if xml_root.findtext("id") != "app.sitara.music":
            errors.append("metainfo.xml <id> must be app.sitara.music")
        if xml_root.findtext("project_license") != "GPL-3.0-or-later":
            errors.append("metainfo.xml <project_license> must be GPL-3.0-or-later")
        rel = xml_root.find("./releases/release")
        if rel is None or not rel.attrib.get("version"):
            errors.append("metainfo.xml missing <release>")
        else:
            versions["flatpak_metainfo"] = rel.attrib["version"]
    except Exception as e:
        errors.append(f"metainfo.xml invalid: {e}")

    desktop_path = fp_dir / "app.sitara.music.desktop"
    if not desktop_path.is_file():
        errors.append("missing app.sitara.music.desktop")
    else:
        dt_txt = read_text(desktop_path)
        for req in ("[Desktop Entry]", "Type=Application", "Exec=sitara", "Icon=app.sitara.music"):
            if req not in dt_txt:
                errors.append(f"app.sitara.music.desktop missing {req}")

    fp_yml = fp_dir / "app.sitara.music.yml"
    if not fp_yml.is_file():
        errors.append("missing app.sitara.music.yml")
    else:
        fy = read_text(fp_yml)
        m = re.search(r"Sitara-linux-x64-([0-9]+\.[0-9]+\.[0-9]+)\.jar", fy)
        if not m:
            errors.append("flatpak yml missing Sitara-linux-x64-<ver>.jar URL")
        else:
            versions["flatpak_yml"] = m.group(1)

    # 6. F-Droid metadata recipe
    fd_path = root / "packaging/fdroid/app.sitara.music.yml"
    if not fd_path.is_file():
        errors.append("missing packaging/fdroid/app.sitara.music.yml")
    else:
        fd = read_text(fd_path)
        m = re.search(r"^CurrentVersion:\s*(\S+)", fd, re.MULTILINE)
        if not m:
            errors.append("fdroid yml missing CurrentVersion")
        else:
            versions["fdroid"] = m.group(1)
        for key in ("License: GPL-3.0-or-later", "Binaries:"):
            if key not in fd:
                errors.append(f"fdroid yml missing {key}")

        # The source disables dependency metadata. A recipe need not rewrite it.
        gradle = root / "app/build.gradle.kts"
        if not gradle.is_file():
            errors.append("missing Android build.gradle.kts for F-Droid validation")
        else:
            block = re.search(r"^[ \t]*dependenciesInfo[ \t]*\{([^{}]*)\}", read_text(gradle), re.MULTILINE)
            for key in ("includeInApk", "includeInBundle"):
                assignments = re.findall(rf"^[ \t]*{key}[ \t]*=[ \t]*(\w+)", block[1], re.MULTILINE) if block else []
                if assignments != ["false"]:
                    errors.append(f"Android dependency metadata must set {key} = false once")

    # 7. Cross-manifest & source-file version parity
    source_specs = [
        ("app_gradle", root / "app/build.gradle.kts", r'^\s*versionName\s*=\s*"([^"]+)"'),
        ("desktop_gradle", root / "desktop/build.gradle.kts", r'^\s*packageVersion\s*=\s*"([^"]+)"'),
        ("ios_project", root / "ios/project.yml", r'^\s*MARKETING_VERSION:\s*"([^"]+)"'),
        ("rust_cargo", root / "rust/sitara-core/Cargo.toml", r'^version\s*=\s*"([^"]+)"'),
    ]
    for label, path, pattern in source_specs:
        if not path.is_file():
            errors.append(f"missing source version file: {path}")
            continue
        m = re.search(pattern, read_text(path), re.MULTILINE)
        if not m:
            errors.append(f"{label} ({path.name}) missing version field")
        else:
            versions[label] = m.group(1)

    unique_vers = set(versions.values())
    if len(unique_vers) > 1:
        errors.append(f"version mismatch across manifests: {versions}")

    # 8. Distribution registry & mandatory release fan-out rule
    stores_path = root / "site/stores.json"
    try:
        stores_doc = json.loads(read_text(stores_path))
        stores = stores_doc.get("stores", [])
        ids = [s.get("id") for s in stores]
        if len(stores) < 12 or len(ids) != len(set(ids)):
            errors.append("site/stores.json must list at least 12 uniquely identified stores")
        for s in stores:
            for key in ("id", "name", "platforms", "tier", "status", "mode", "url"):
                if not s.get(key):
                    errors.append(f"site/stores.json store {s.get('id')} missing {key}")
        allowed_tiers = {"zero-gate", "auto-secret", "vendor-console", "not-a-store"}
        bad_tiers = {s.get("tier") for s in stores} - allowed_tiers
        if bad_tiers:
            errors.append(f"site/stores.json invalid tiers: {sorted(bad_tiers)}")
        if not any(s.get("id") == "morphe" and s.get("tier") == "not-a-store" for s in stores):
            errors.append("site/stores.json must mark Morphe as not-a-store")
        if unique_vers and str(stores_doc.get("version", "")) not in unique_vers:
            errors.append(f"site/stores.json version {stores_doc.get('version')} != manifest version {sorted(unique_vers)}")
    except Exception as e:
        errors.append(f"site/stores.json invalid: {e}")

    for rel in ("docs/DISTRIBUTION.md", "tools/publish_stores.py"):
        if not (root / rel).is_file():
            errors.append(f"missing distribution file: {rel}")
    wf = root / ".github/workflows/release.yml"
    if not wf.is_file() or "tools/publish_stores.py" not in read_text(wf):
        errors.append("release.yml must invoke tools/publish_stores.py on every release")
    agents = root / "AGENTS.md"
    if not agents.is_file() or "Release distribution rule" not in read_text(agents):
        errors.append("AGENTS.md missing mandatory Release distribution rule")
    readme = root / "README.md"
    if not readme.is_file() or "docs/DISTRIBUTION.md" not in read_text(readme):
        errors.append("README.md must link docs/DISTRIBUTION.md")

    return errors


def sync_all(
    root: Path,
    version: str,
    build_code: str,
    dmg_sha256: str | None = None,
    msi_sha256: str | None = None,
    msi_product_code: str | None = None,
    linux_jar_sha256: str | None = None,
    ipa_size: int | None = None,
    release_date: str | None = None,
) -> list[str]:
    updated: list[str] = []
    date_str = release_date or dt.date.today().isoformat()

    # Homebrew Cask
    cask_path = root / "Casks/sitara.rb"
    if cask_path.is_file():
        txt = read_text(cask_path)
        txt = re.sub(r'(^\s*version\s+)"[^"]+"', rf'\1"{version}"', txt, count=1, flags=re.MULTILINE)
        if dmg_sha256:
            txt = re.sub(r"^\s*sha256\s+.*$", f'  sha256 "{dmg_sha256.lower()}"', txt, count=1, flags=re.MULTILINE)
        cask_path.write_text(txt, encoding="utf-8")
        updated.append(str(cask_path.relative_to(root)))

    # Winget manifests
    wg_base = root / "packaging/winget/manifests/m/MuhibKarim/Sitara"
    ver_dirs = sorted([d for d in wg_base.iterdir() if d.is_dir()]) if wg_base.is_dir() else []
    target_dir = wg_base / version
    if ver_dirs and ver_dirs[-1] != target_dir and not target_dir.exists():
        ver_dirs[-1].rename(target_dir)
    if target_dir.is_dir():
        for p in sorted(target_dir.glob("*.yaml")):
            txt = read_text(p)
            txt = re.sub(r"^PackageVersion:\s*\S+", f"PackageVersion: {version}", txt, flags=re.MULTILINE)
            txt = re.sub(r"releases/tag/v[0-9]+\.[0-9]+\.[0-9]+", f"releases/tag/v{version}", txt)
            txt = re.sub(
                r"releases/download/v[0-9]+\.[0-9]+\.[0-9]+/Sitara-[0-9]+\.[0-9]+\.[0-9]+\.msi",
                f"releases/download/v{version}/Sitara-{version}.msi",
                txt,
            )
            if msi_sha256:
                txt = re.sub(r"^(\s*InstallerSha256:\s*)\S+", rf"\g<1>{msi_sha256.upper()}", txt, flags=re.MULTILINE)
            if msi_product_code:
                pc = msi_product_code.strip()
                if not pc.startswith("{"):
                    pc = "{" + pc + "}"
                pc = pc.upper()
                txt = re.sub(r"^(\s*ProductCode:\s*)'[^']+'", rf"\g<1>'{pc}'", txt, flags=re.MULTILINE)
                txt = re.sub(r"^(\s*-\s*ProductCode:\s*)'[^']+'", rf"\g<1>'{pc}'", txt, flags=re.MULTILINE)
            p.write_text(txt, encoding="utf-8")
            updated.append(str(p.relative_to(root)))

    # Flatpak yml & metainfo.xml
    fp_yml = root / "packaging/flatpak/app.sitara.music.yml"
    if fp_yml.is_file():
        txt = read_text(fp_yml)
        txt = re.sub(
            r"releases/download/v[0-9]+\.[0-9]+\.[0-9]+/Sitara-linux-x64-[0-9]+\.[0-9]+\.[0-9]+\.jar",
            f"releases/download/v{version}/Sitara-linux-x64-{version}.jar",
            txt,
        )
        if linux_jar_sha256:
            txt = re.sub(r"^(\s*sha256:\s*)[0-9a-fA-F]{64}", rf"\g<1>{linux_jar_sha256.lower()}", txt, count=1, flags=re.MULTILINE)
        fp_yml.write_text(txt, encoding="utf-8")
        updated.append(str(fp_yml.relative_to(root)))

    meta_path = root / "packaging/flatpak/app.sitara.music.metainfo.xml"
    if meta_path.is_file():
        txt = read_text(meta_path)
        if f'version="{version}"' not in txt:
            block = (
                f'    <release version="{version}" date="{date_str}">\n'
                f'      <url type="details">https://github.com/muhib-karim/sitara/releases/tag/v{version}</url>\n'
                f'    </release>\n'
            )
            txt = txt.replace("<releases>\n", "<releases>\n" + block, 1)
            meta_path.write_text(txt, encoding="utf-8")
            updated.append(str(meta_path.relative_to(root)))

    # F-Droid yml
    fd_path = root / "packaging/fdroid/app.sitara.music.yml"
    if fd_path.is_file():
        txt = read_text(fd_path)
        txt = re.sub(r"^CurrentVersion:\s*\S+", f"CurrentVersion: {version}", txt, flags=re.MULTILINE)
        txt = re.sub(r"^CurrentVersionCode:\s*\S+", f"CurrentVersionCode: {build_code}", txt, flags=re.MULTILINE)
        txt = re.sub(r"(- versionName:\s*)\S+", rf"\g<1>{version}", txt)
        txt = re.sub(r"(\s+versionCode:\s*)\S+", rf"\g<1>{build_code}", txt)
        txt = re.sub(r"(\s+commit:\s*)v\S+", rf"\g<1>v{version}", txt)
        fd_path.write_text(txt, encoding="utf-8")
        updated.append(str(fd_path.relative_to(root)))

    # AltStore JSON
    alt_path = root / "site/altstore.json"
    if alt_path.is_file() and ipa_size:
        data = json.loads(read_text(alt_path))
        vers = data["apps"][0]["versions"]
        if vers and vers[0].get("version") == version:
            vers[0]["size"] = int(ipa_size)
            vers[0]["buildVersion"] = str(build_code)
            vers[0]["date"] = date_str
        elif vers:
            vers.insert(0, {
                "version": version,
                "buildVersion": str(build_code),
                "date": date_str,
                "localizedDescription": f"Sitara v{version} release.",
                "downloadURL": f"https://github.com/muhib-karim/sitara/releases/download/v{version}/Sitara-v{version}-unsigned.ipa",
                "size": int(ipa_size),
                "minOSVersion": vers[0].get("minOSVersion", "17.0"),
            })
        alt_path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
        updated.append(str(alt_path.relative_to(root)))

    # Distribution registry version
    stores_path = root / "site/stores.json"
    if stores_path.is_file():
        data = json.loads(read_text(stores_path))
        if data.get("version") != version:
            data["version"] = version
            stores_path.write_text(json.dumps(data, indent=2) + "\n", encoding="utf-8")
            updated.append(str(stores_path.relative_to(root)))

    return updated


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--root", type=Path, default=ROOT)
    ap.add_argument("--validate", action="store_true")
    ap.add_argument("--sync", action="store_true")
    ap.add_argument("--version")
    ap.add_argument("--build-code")
    ap.add_argument("--dmg-sha256")
    ap.add_argument("--msi-sha256")
    ap.add_argument("--msi-product-code")
    ap.add_argument("--linux-jar-sha256")
    ap.add_argument("--ipa-size", type=int)
    ap.add_argument("--date")
    args = ap.parse_args(argv)

    if args.sync:
        if not args.version or not args.build_code:
            ap.error("--sync requires --version and --build-code")
        updated = sync_all(
            args.root,
            args.version,
            args.build_code,
            dmg_sha256=args.dmg_sha256,
            msi_sha256=args.msi_sha256,
            msi_product_code=args.msi_product_code,
            linux_jar_sha256=args.linux_jar_sha256,
            ipa_size=args.ipa_size,
            release_date=args.date,
        )
        print("SYNCED:", ", ".join(updated))

    if args.validate or not args.sync:
        errs = validate_all(args.root)
        if errs:
            for e in errs:
                print(f"ERROR: {e}", file=sys.stderr)
            return 1
        print("PACKAGING_VALID_OK")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
