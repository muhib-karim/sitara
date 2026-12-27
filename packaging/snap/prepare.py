#!/usr/bin/env python3
"""Stage the exact published Sitara desktop .deb without running its install hooks."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile

REPO = 'muhib-karim/sitara'


def fetch(name, release, inputs, cache):
    matches = [a for a in release['assets'] if a['name'] == name and a['state'] == 'uploaded']
    if len(matches) != 1:
        raise ValueError(f'{name}: expected exactly one uploaded asset')
    asset = matches[0]
    target = inputs / name
    if cache is None:
        subprocess.run(['gh', 'release', 'download', release['tag_name'], '--repo', REPO,
                        '--pattern', name, '--dir', str(inputs)], check=True)
    else:
        shutil.copyfile(cache / name, target)
    digest = hashlib.sha256()
    with target.open('rb') as handle:
        for chunk in iter(lambda: handle.read(1024 * 1024), b''):
            digest.update(chunk)
    actual = digest.hexdigest()
    if asset.get('digest') != f'sha256:{actual}' or target.stat().st_size != asset.get('size'):
        raise ValueError(f'{name}: GitHub digest or size mismatch')
    return target, actual


def prepare(tag, release, project, cache):
    if not re.fullmatch(r'v[0-9]+\.[0-9]+\.[0-9]+', tag):
        raise ValueError('expected an exact stable version tag')
    version = tag[1:]
    if (tag != release.get('tag_name') or release['draft'] or release['prerelease']
            or not release.get('published_at')
            or release.get('html_url') != f'https://github.com/{REPO}/releases/tag/{tag}'):
        raise ValueError('release is not the canonical published stable tag')
    manifest = project / 'snap' / 'snapcraft.yaml'
    payload = project / 'payload'
    if payload.exists() or payload.is_symlink():
        raise ValueError('start with a clean staging directory')
    spec = manifest.read_text()
    if spec.count('RELEASE_VERSION') != 1:
        raise ValueError('version marker missing or duplicated')
    deb_name = f'sitara_{version}_amd64.deb'
    with tempfile.TemporaryDirectory() as scratch:
        scratch = Path(scratch)
        checksum_file, _ = fetch('SHA256SUMS.desktop-linux', release, scratch, cache)
        deb, digest = fetch(deb_name, release, scratch, cache)
        checksums = [row.split()[0] for row in checksum_file.read_text().splitlines()
                     if len(row.split()) == 2 and row.split()[1].lstrip('*') == deb_name]
        if checksums != [digest]:
            raise ValueError('release checksum missing, duplicated, or different')
        for field, expected in [('Package', 'sitara'), ('Architecture', 'amd64'), ('Version', version)]:
            actual = subprocess.check_output(['dpkg-deb', '-f', deb, field], text=True).strip()
            if actual != expected:
                raise ValueError(f'{field}: {actual!r} did not match {expected!r}')
        unpacked = scratch / 'unpacked'
        subprocess.run(['dpkg-deb', '-x', deb, unpacked], check=True)
        source = unpacked / 'opt/sitara'
        for needed in ('bin/Sitara', 'lib/Sitara.png', 'lib/runtime/release', 'lib/sitara-Sitara.desktop'):
            file = source / needed
            if file.is_symlink() or not file.is_file():
                raise ValueError(f'unexpected package layout: {needed}')
        for item in source.rglob('*'):
            if item.is_symlink() and not item.resolve().is_relative_to(source.resolve()):
                raise ValueError('application symlink leaves its payload')
        if not (source / 'bin/Sitara').stat().st_mode & 0o100:
            raise ValueError('release launcher is not executable')
        shutil.copytree(source, payload / 'opt/sitara', symlinks=True)
    gui = project / 'snap' / 'gui'
    gui.mkdir()
    shutil.copyfile(payload / 'opt/sitara/lib/Sitara.png', gui / 'sitara.png')
    desktop = payload / 'usr/share/applications/sitara.desktop'
    desktop.parent.mkdir(parents=True)
    desktop.write_text('[Desktop Entry]\nType=Application\nName=Sitara\nExec=sitara\n'
                       'Icon=${SNAP}/meta/gui/sitara.png\n'
                       'Terminal=false\nCategories=AudioVideo;Audio;Player;\n')
    manifest.write_text(spec.replace('RELEASE_VERSION', version))
    return digest


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('tag')
    parser.add_argument('--project', type=Path, required=True)
    parser.add_argument('--release-fixture', type=Path)
    parser.add_argument('--asset-cache', type=Path)
    args = parser.parse_args()
    if bool(args.release_fixture) != bool(args.asset_cache):
        parser.error('release fixture and asset cache must be given together')
    if not re.fullmatch(r'v[0-9]+\.[0-9]+\.[0-9]+', args.tag):
        parser.error('expected an exact stable version tag')
    if args.release_fixture:
        release = json.loads(args.release_fixture.read_bytes())
    else:
        release = json.loads(subprocess.check_output(['gh', 'api', f'repos/{REPO}/releases/tags/{args.tag}']))
    print(f'Release .deb SHA-256: {prepare(args.tag, release, args.project, args.asset_cache)}')


if __name__ == '__main__':
    main()
