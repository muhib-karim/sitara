#!/usr/bin/env python3
"""Fan out a Sitara release to every store, feed, tap and package manager CI can reach.

Tier 1 (zero-gate) channels publish from the tag push itself: GitHub Releases,
GitHub Pages feeds (AltStore, Obtainium, stores.json), the in-repo Homebrew tap,
a release-attached Scoop manifest, and Komi Store's GitHub-release index.

Tier 2 (auto-secret) channels open their upstream submission automatically on
every release as soon as their secret exists: F-Droid (GitLab MR), WinGet
(GitHub PR), AUR (SSH push), Chocolatey (API push). Initial IzzyOnDroid
inclusion remains manual because it requires contributor declarations.
Unconfigured channels are reported by secret name in the run summary — never
skipped silently. Flathub's submission policy forbids AI-automated PRs, so this
tool only prepares its manifest (`app.sitara.music.flathub.yml` release asset)
for a human submission.

Tier 3 vendor consoles (Google Play, App Store, Snap Store, Amazon, Samsung,
Huawei) require account onboarding and are listed as manual.
"""

from __future__ import annotations

import argparse
import base64
import hashlib
import io
import json
import os
import re
import subprocess
import sys
import tempfile
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
API = "https://api.github.com"
UPLOADS = "https://uploads.github.com"
GITLAB = "https://gitlab.com/api/v4"
HOMEPAGE = "https://muhib-karim.github.io/sitara/"
DESCRIPTION = (
    "Open-source 8-surface music studio with bundled audio, Rust DSP, AutoEQ, "
    "SponsorBlock and 6-script karaoke"
)
REPO = "muhib-karim/sitara"
AUR_COMMIT_EMAIL = "62206502+muhib-karim@users.noreply.github.com"

REQUIRED_ASSETS = (
    "sitara-{tag}.apk",
    "Sitara-{tag}-unsigned.ipa",
    "Sitara-{version}.dmg",
    "Sitara-{version}.msi",
    "sitara_{version}_amd64.deb",
    "Sitara-linux-x64-{version}.jar",
    "Sitara-windows-x64-{version}.jar",
    "Sitara-macos-arm64-{version}.jar",
)

SECRET_NAMES = (
    "FDROID_GITLAB_TOKEN",
    "WINGET_GITHUB_TOKEN",
    "AUR_SSH_PRIVATE_KEY",
    "CHOCO_API_KEY",
    "SNAPCRAFT_STORE_CREDENTIALS",
)


class PublishError(RuntimeError):
    def __init__(self, message: str, status: int | None = None):
        super().__init__(message)
        self.status = status


class _RedirectHandler(urllib.request.HTTPRedirectHandler):
    """Strip Authorization when a redirect crosses hosts (e.g. GitHub -> Azure)."""

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        new = super().redirect_request(req, fp, code, msg, headers, newurl)
        if new is None:
            return None
        old_host = urllib.parse.urlsplit(req.full_url).netloc
        new_host = urllib.parse.urlsplit(newurl).netloc
        if old_host != new_host:
            for store in (new.headers, new.unredirected_hdrs):
                for key in [k for k in store if k.lower() == "authorization"]:
                    store.pop(key, None)
        return new


_OPENER = urllib.request.build_opener(_RedirectHandler())


def http_request(
    method: str,
    url: str,
    token: str | None = None,
    payload=None,
    data: bytes | None = None,
    headers: dict[str, str] | None = None,
    timeout: int = 60,
    auth_header: str | None = None,
) -> tuple[int, bytes]:
    req_headers = {"User-Agent": "sitara-publish-stores", "Accept": "application/vnd.github+json"}
    if headers:
        req_headers.update(headers)
    if auth_header:
        req_headers["Authorization"] = auth_header
    elif token:
        req_headers.setdefault("Authorization", f"Bearer {token}")
    body = data
    if payload is not None:
        body = json.dumps(payload).encode("utf-8")
        req_headers.setdefault("Content-Type", "application/json")
    req = urllib.request.Request(url, data=body, method=method, headers=req_headers)
    try:
        with _OPENER.open(req, timeout=timeout) as resp:
            return resp.status, resp.read()
    except urllib.error.HTTPError as e:
        snippet = e.read().decode("utf-8", "replace")[:500]
        raise PublishError(f"{method} {url} -> HTTP {e.code}: {snippet}", e.code) from None
    except urllib.error.URLError as e:
        raise PublishError(f"{method} {url} -> {e.reason}") from None


def http_json(method: str, url: str, token: str | None = None, payload=None, **kw):
    _, body = http_request(method, url, token=token, payload=payload, **kw)
    if not body:
        return {}
    return json.loads(body.decode("utf-8"))


def gh(method: str, path: str, token: str, payload=None, **kw):
    return http_json(method, path if path.startswith("http") else API + path, token, payload, **kw)


def load_stores(root: Path = ROOT) -> dict:
    return json.loads((root / "site/stores.json").read_text(encoding="utf-8"))


def parse_checksums(text: str) -> dict[str, str]:
    out: dict[str, str] = {}
    for line in text.splitlines():
        m = re.match(r"^\s*([0-9a-fA-F]{64})\s+\*?(.+?)\s*$", line)
        if m:
            out[m.group(2)] = m.group(1).lower()
    return out


def download_checksums(repo: str, release: dict, token: str | None) -> dict[str, str]:
    sums: dict[str, str] = {}
    for asset in release.get("assets", []):
        if not asset["name"].startswith("SHA256SUMS"):
            continue
        _, data = http_request(
            "GET",
            f"{API}/repos/{repo}/releases/assets/{asset['id']}",
            token=token,
            headers={"Accept": "application/octet-stream"},
        )
        sums.update(parse_checksums(data.decode("utf-8", "replace")))
    return sums


def upload_release_asset(repo: str, release: dict, name: str, data: bytes, token: str) -> str:
    for asset in release.get("assets", []):
        if asset["name"] == name:
            http_request("DELETE", f"{API}/repos/{repo}/releases/assets/{asset['id']}", token=token)
    url = f"{UPLOADS}/repos/{repo}/releases/{release['id']}/assets?name={urllib.parse.quote(name)}"
    _, body = http_request(
        "POST",
        url,
        token=token,
        data=data,
        headers={"Content-Type": "application/octet-stream"},
    )
    return json.loads(body.decode("utf-8")).get("browser_download_url", name)


# ---------------------------------------------------------------------------
# Pure artifact builders
# ---------------------------------------------------------------------------


def build_scoop_manifest(version: str, msi_url: str, msi_sha256: str) -> str:
    manifest = {
        "version": version,
        "description": DESCRIPTION,
        "homepage": HOMEPAGE,
        "license": "GPL-3.0-or-later",
        "notes": "Run from an elevated PowerShell; the MSI installs Sitara per-machine.",
        "architecture": {
            "64bit": {"url": msi_url, "hash": msi_sha256.lower()},
        },
        "post_install": [
            "Start-Process msiexec.exe -ArgumentList '/i', \"$dir\\Sitara-%s.msi\", '/qn', '/norestart' -Wait" % version
        ],
        "pre_uninstall": [
            "Start-Process msiexec.exe -ArgumentList '/x', \"$dir\\Sitara-%s.msi\", '/qn', '/norestart' -Wait" % version
        ],
        "checkver": {"github": f"https://github.com/{REPO}"},
        "autoupdate": {
            "architecture": {
                "64bit": {
                    "url": f"https://github.com/{REPO}/releases/download/v$version/Sitara-$version.msi",
                    "hash": {
                        "url": f"https://github.com/{REPO}/releases/download/v$version/SHA256SUMS.desktop-windows",
                        "regex": r"([0-9a-fA-F]{64})\s+\*?Sitara-[0-9.]+\.msi",
                    },
                }
            }
        },
    }
    return json.dumps(manifest, indent=2) + "\n"


def build_pkgbuild(version: str, jar_url: str, jar_sha256: str) -> str:
    return f"""# Maintainer: Muhib Karim
pkgname=sitara
pkgver={version}
pkgrel=1
pkgdesc="{DESCRIPTION} (portable JAR launcher)"
arch=('x86_64')
url="{HOMEPAGE}"
license=('GPL-3.0-or-later')
depends=('java-runtime' 'ffmpeg')
provides=('sitara')
conflicts=('sitara-bin' 'sitara-git')
options=('!strip')
source=("sitara-$pkgver.jar::{jar_url}")
sha256sums=('{jar_sha256.lower()}')

package() {{
  install -Dm644 "$srcdir/sitara-$pkgver.jar" "$pkgdir/opt/sitara/Sitara.jar"
  install -d "$pkgdir/usr/bin"
  printf '%s\\n' '#!/bin/sh' 'exec java -jar /opt/sitara/Sitara.jar "$@"' > "$pkgdir/usr/bin/sitara"
  chmod 755 "$pkgdir/usr/bin/sitara"
  install -Dm644 /dev/null "$pkgdir/usr/share/applications/app.sitara.music.desktop"
  cat > "$pkgdir/usr/share/applications/app.sitara.music.desktop" <<'DESKTOP'
[Desktop Entry]
Name=Sitara
Comment={DESCRIPTION}
Exec=sitara
Type=Application
Categories=AudioVideo;Audio;Music;Player;
Terminal=false
DESKTOP
}}
"""


def build_srcinfo(version: str, jar_url: str, jar_sha256: str) -> str:
    return (
        f"pkgbase = sitara\n"
        f"\tpkgdesc = {DESCRIPTION} (portable JAR launcher)\n"
        f"\tpkgver = {version}\n"
        f"\tpkgrel = 1\n"
        f"\turl = {HOMEPAGE}\n"
        f"\tarch = x86_64\n"
        f"\tlicense = GPL-3.0-or-later\n"
        f"\tdepends = java-runtime\n"
        f"\tdepends = ffmpeg\n"
        f"\tprovides = sitara\n"
        f"\tconflicts = sitara-bin\n"
        f"\tconflicts = sitara-git\n"
        f"\toptions = !strip\n"
        f"\tsource = sitara-{version}.jar::{jar_url}\n"
        f"\tsha256sums = {jar_sha256.lower()}\n\n"
        f"pkgname = sitara\n"
    )


def build_chocolatey_nupkg(version: str, msi_url: str, msi_sha256: str) -> bytes:
    nuspec = f"""<?xml version="1.0" encoding="utf-8"?>
<package xmlns="http://schemas.microsoft.com/packaging/2015/06/nuspec.xsd">
  <metadata>
    <id>sitara</id>
    <version>{version}</version>
    <title>Sitara</title>
    <authors>Muhib Karim</authors>
    <projectUrl>{HOMEPAGE}</projectUrl>
    <licenseUrl>https://github.com/{REPO}/blob/main/LICENSE</licenseUrl>
    <projectSourceUrl>https://github.com/{REPO}</projectSourceUrl>
    <requireLicenseAcceptance>false</requireLicenseAcceptance>
    <description>{DESCRIPTION}.</description>
    <summary>Carbon Studio music player for macOS, Windows and Linux</summary>
    <tags>music player audio flac rust dsp autoeq karaoke</tags>
  </metadata>
</package>
"""
    install_ps1 = f"""$ErrorActionPreference = 'Stop'
$packageArgs = @{{
  packageName    = 'sitara'
  fileType       = 'msi'
  url64bit       = '{msi_url}'
  checksum64     = '{msi_sha256.lower()}'
  checksumType64 = 'sha256'
  silentArgs     = '/qn /norestart'
  validExitCodes = @(0, 3010)
}}
Install-ChocolateyPackage @packageArgs
"""
    uninstall_ps1 = """$ErrorActionPreference = 'Stop'
$packageName = 'sitara'
$softwareName = 'Sitara*'
$keyNames = @(
  'HKLM:\\SOFTWARE\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\*',
  'HKLM:\\SOFTWARE\\WOW6432Node\\Microsoft\\Windows\\CurrentVersion\\Uninstall\\*'
)
$keys = Get-ChildItem $keyNames -ErrorAction SilentlyContinue | Where-Object { $_.GetValue('DisplayName') -like $softwareName }
foreach ($key in $keys) {
  $msiProductCode = $key.PSChildName
  if ($msiProductCode -match '[{}|]') {
    $silentArgs = "/x $msiProductCode /qn /norestart"
    $exitCode = (Start-Process -FilePath "msiexec.exe" -ArgumentList $silentArgs -Wait -PassThru).ExitCode
    if ($exitCode -notin @(0, 3010, 1605)) { throw "msiexec exited with $exitCode" }
  }
}
"""
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as zf:
        zf.writestr("sitara.nuspec", nuspec)
        zf.writestr("tools/chocolateyInstall.ps1", install_ps1)
        zf.writestr("tools/chocolateyUninstall.ps1", uninstall_ps1)
        zf.writestr("[Content_Types].xml", '<?xml version="1.0" encoding="utf-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="nuspec" ContentType="application/octet"/><Default Extension="ps1" ContentType="application/octet"/></Types>')
    return buf.getvalue()


def build_flathub_manifest(root: Path, version: str, jar_sha256: str | None = None) -> str:
    """Rewrite the repo-local Flatpak manifest into a self-contained Flathub submission manifest."""
    text = (root / "packaging/flatpak/app.sitara.music.yml").read_text(encoding="utf-8")
    raw = f"https://raw.githubusercontent.com/{REPO}/v{version}"
    mapping = {
        "app.sitara.music.desktop": f"{raw}/packaging/flatpak/app.sitara.music.desktop",
        "app.sitara.music.metainfo.xml": f"{raw}/packaging/flatpak/app.sitara.music.metainfo.xml",
        "../../desktop/src/main/resources/icons/sitara.png": f"{raw}/desktop/src/main/resources/icons/sitara.png",
    }
    for local, url in mapping.items():
        src = (root / "packaging/flatpak" / local).resolve()
        sha = hashlib.sha256(src.read_bytes()).hexdigest()
        text = text.replace(
            f"        path: {local}\n",
            f"        url: {url}\n        sha256: {sha}\n",
        )
    text = re.sub(
        r"releases/download/v[0-9]+\.[0-9]+\.[0-9]+/Sitara-linux-x64-[0-9]+\.[0-9]+\.[0-9]+\.jar",
        f"releases/download/v{version}/Sitara-linux-x64-{version}.jar",
        text,
    )
    if jar_sha256:
        text = re.sub(
            r"^(\s*sha256:\s*)[0-9a-fA-F]{64}",
            rf"\g<1>{jar_sha256.lower()}",
            text,
            count=1,
            flags=re.MULTILINE,
        )
    return text


def winget_pr_title(version: str, token: str) -> str:
    try:
        gh("GET", "/repos/microsoft/winget-pkgs/contents/manifests/m/MuhibKarim/Sitara", token)
        return f"Update: MuhibKarim.Sitara to {version}"
    except PublishError as e:
        if e.status != 404:
            raise
        return f"New package: MuhibKarim.Sitara version {version}"


def winget_pr_body(version: str) -> str:
    return (
        f"## 📖 Description\n"
        f"Submission of `MuhibKarim.Sitara` version {version} — Sitara, an open-source GPL-3.0 music "
        f"studio for Windows with bundled mpv audio, Rust DSP, AutoEQ and 6-script karaoke.\n\n"
        f"- Source: https://github.com/{REPO}\n"
        f"- Homepage: {HOMEPAGE}\n"
        f"- MSI (x64, machine scope): https://github.com/{REPO}/releases/download/v{version}/Sitara-{version}.msi\n\n"
        f"## ✅ Checklist\n"
        f"- [ ] Signed the Contributor License Agreement\n"
        f"- [x] Linked to an issue (if applicable) — n/a\n\n"
        f"## 📦 Manifest Checklist\n"
        f"- [x] Checked that there aren't other open pull requests for the same manifest update/change\n"
        f"- [x] This PR only modifies one (1) manifest\n"
        f"- [ ] Validated manifest locally with `winget validate --manifest <path>`\n"
        f"- [ ] Tested manifest locally with `winget install --manifest <path>`\n"
        f"- [ ] Manifest conforms to the 1.28 schema\n\n"
        f"> Automated submission from the Sitara release pipeline (`tools/publish_stores.py`).\n"
    )


# ---------------------------------------------------------------------------
# External submission adapters
# ---------------------------------------------------------------------------


def _gh_user(token: str) -> str:
    return gh("GET", "/user", token)["login"]


def ensure_fork(upstream: str, token: str) -> tuple[str, str]:
    login = _gh_user(token)
    _, name = upstream.split("/", 1)
    fork_full = f"{login}/{name}"
    try:
        gh("GET", f"/repos/{fork_full}", token)
        return login, name
    except PublishError as e:
        if e.status != 404:
            raise
    gh("POST", f"/repos/{upstream}/forks", token, {})
    for _ in range(12):
        time.sleep(5)
        try:
            gh("GET", f"/repos/{fork_full}", token)
            return login, name
        except PublishError:
            continue
    raise PublishError(f"fork of {upstream} did not become ready in time")


def submit_github_pr(
    upstream: str,
    base: str,
    branch: str,
    files: dict[str, str],
    title: str,
    body: str,
    token: str,
) -> tuple[str, str]:
    login, fork_name = ensure_fork(upstream, token)
    q = urllib.parse.urlencode({"state": "open", "head": f"{login}:{branch}"})
    existing = gh("GET", f"/repos/{upstream}/pulls?{q}", token)
    if existing:
        return "already-submitted", existing[0]["html_url"]
    ref = gh("GET", f"/repos/{upstream}/git/ref/heads/{base}", token)
    base_sha = ref["object"]["sha"]
    try:
        gh("POST", f"/repos/{login}/{fork_name}/git/refs", token, {"ref": f"refs/heads/{branch}", "sha": base_sha})
    except PublishError as e:
        if e.status != 422:
            raise
        gh("PATCH", f"/repos/{login}/{fork_name}/git/refs/heads/{branch}", token, {"sha": base_sha, "force": True})
    base_commit = gh("GET", f"/repos/{login}/{fork_name}/git/commits/{base_sha}", token)
    tree = []
    for path, content in files.items():
        blob = gh("POST", f"/repos/{login}/{fork_name}/git/blobs", token, {"content": content, "encoding": "utf-8"})
        tree.append({"path": path, "mode": "100644", "type": "blob", "sha": blob["sha"]})
    new_tree = gh(
        "POST",
        f"/repos/{login}/{fork_name}/git/trees",
        token,
        {"base_tree": base_commit["tree"]["sha"], "tree": tree},
    )
    commit = gh(
        "POST",
        f"/repos/{login}/{fork_name}/git/commits",
        token,
        {"message": f"{title}\n\n{body}", "tree": new_tree["sha"], "parents": [base_sha]},
    )
    gh("PATCH", f"/repos/{login}/{fork_name}/git/refs/heads/{branch}", token, {"sha": commit["sha"], "force": True})
    pr = gh(
        "POST",
        f"/repos/{upstream}/pulls",
        token,
        {"title": title, "head": f"{login}:{branch}", "base": base, "body": body},
    )
    return "submitted", pr["html_url"]


def submit_gitlab_mr(
    project_path: str,
    token: str,
    base_branch: str,
    branch: str,
    file_path: str,
    content: str,
    title: str,
    description: str,
) -> tuple[str, str]:
    enc = urllib.parse.quote(project_path, safe="")
    proj = http_json("GET", f"{GITLAB}/projects/{enc}", None, headers={"PRIVATE-TOKEN": token})
    pid = proj["id"]
    q = urllib.parse.urlencode({"state": "opened", "source_branch": branch})
    mrs = http_json("GET", f"{GITLAB}/projects/{pid}/merge_requests?{q}", None, headers={"PRIVATE-TOKEN": token})
    if mrs:
        return "already-submitted", mrs[0]["web_url"]
    try:
        http_json(
            "POST",
            f"{GITLAB}/projects/{pid}/repository/branches",
            None,
            {"branch": branch, "ref": base_branch or proj.get("default_branch", "master")},
            headers={"PRIVATE-TOKEN": token},
        )
    except PublishError as e:
        if e.status != 400:
            raise
    exists = False
    try:
        http_json(
            "GET",
            f"{GITLAB}/projects/{pid}/repository/files/{urllib.parse.quote(file_path, safe='')}?ref={branch}",
            None,
            headers={"PRIVATE-TOKEN": token},
        )
        exists = True
    except PublishError as e:
        if e.status != 404:
            raise
    http_json(
        "POST",
        f"{GITLAB}/projects/{pid}/repository/commits",
        None,
        {
            "branch": branch,
            "commit_message": title,
            "actions": [{"action": "update" if exists else "create", "file_path": file_path, "content": content}],
        },
        headers={"PRIVATE-TOKEN": token},
    )
    mr = http_json(
        "POST",
        f"{GITLAB}/projects/{pid}/merge_requests",
        None,
        {
            "source_branch": branch,
            "target_branch": base_branch or proj.get("default_branch", "master"),
            "title": title,
            "description": description,
            "remove_source_branch": True,
        },
        headers={"PRIVATE-TOKEN": token},
    )
    return "submitted", mr["web_url"]


def push_aur(version: str, pkgbuild: str, srcinfo: str, key_material: str) -> tuple[str, str]:
    key_text = key_material
    if "BEGIN" not in key_text:
        try:
            key_text = base64.b64decode(key_text).decode("utf-8")
        except Exception:
            pass
    with tempfile.TemporaryDirectory() as tmp:
        tmp_path = Path(tmp)
        key_path = tmp_path / "aur_key"
        key_path.write_text(key_text if key_text.endswith("\n") else key_text + "\n", encoding="utf-8")
        key_path.chmod(0o600)
        repo_dir = tmp_path / "sitara"
        repo_dir.mkdir()
        (repo_dir / "PKGBUILD").write_text(pkgbuild, encoding="utf-8")
        (repo_dir / ".SRCINFO").write_text(srcinfo, encoding="utf-8")
        env = dict(os.environ)
        env["GIT_SSH_COMMAND"] = f"ssh -i {key_path} -o StrictHostKeyChecking=accept-new -o IdentitiesOnly=yes"
        def git(*args: str, check: bool = True):
            return subprocess.run(
                ["git", "-C", str(repo_dir), *args],
                check=check, capture_output=True, text=True, env=env,
            )
        git("init", "-b", "master")
        git("config", "user.name", "Muhib Karim")
        git("config", "user.email", AUR_COMMIT_EMAIL)
        git("add", "PKGBUILD", ".SRCINFO")
        git("commit", "-m", f"sitara {version}")
        git("remote", "add", "origin", "ssh://aur@aur.archlinux.org/sitara.git")
        result = git("push", "origin", "master", check=False)
        if result.returncode != 0:
            raise PublishError(f"AUR push failed: {result.stderr.strip()[:400]}")
    return "submitted", f"https://aur.archlinux.org/packages/sitara"


def push_chocolatey(version: str, nupkg: bytes, api_key: str) -> tuple[str, str]:
    boundary = f"----sitara{uuid.uuid4().hex}"
    body = (
        f"--{boundary}\r\n"
        f'Content-Disposition: form-data; name="package"; filename="sitara.{version}.nupkg"\r\n'
        f"Content-Type: application/octet-stream\r\n\r\n"
    ).encode("utf-8") + nupkg + f"\r\n--{boundary}--\r\n".encode("utf-8")
    http_request(
        "PUT",
        "https://push.chocolatey.org/api/v2/package/",
        token=None,
        data=body,
        headers={
            "X-NuGet-ApiKey": api_key,
            "Content-Type": f"multipart/form-data; boundary={boundary}",
            "Accept": "application/json",
        },
        timeout=180,
    )
    return "submitted", f"https://community.chocolatey.org/packages/sitara/{version}"


# ---------------------------------------------------------------------------
# Orchestration
# ---------------------------------------------------------------------------


def _result(store: dict, status: str, detail: str, url: str | None = None) -> dict:
    return {
        "id": store["id"],
        "name": store["name"],
        "platforms": store["platforms"],
        "tier": store["tier"],
        "status": status,
        "detail": detail,
        "url": url or store.get("url", ""),
        "secret": store.get("secret", ""),
    }


def format_summary(results: list[dict], tag: str) -> str:
    lines = [f"### Multi-store distribution — {tag}", "", "| Channel | Platforms | Result | Detail |", "| --- | --- | --- | --- |"]
    for r in results:
        detail = str(r["detail"]).replace("|", "\\|").replace("\n", " ")[:240]
        lines.append(f"| **{r['name']}** | {r['platforms']} | `{r['status']}` | {detail} |")
    missing = sorted({r["secret"] for r in results if r["status"] == "skipped-unconfigured" and r.get("secret")})
    if missing:
        lines += [
            "",
            "Secrets that activate the remaining automatic channels (add under repo Settings → Secrets → Actions):",
            "",
            *[f"- `{s}`" for s in missing],
        ]
    failed = [r for r in results if r["status"] == "failed"]
    lines += ["", f"Channels: {len(results)} · failed: {len(failed)} · awaiting secret: {sum(1 for r in results if r['status'] == 'skipped-unconfigured')}"]
    return "\n".join(lines) + "\n"


def publish_all(
    version: str,
    tag: str,
    repo: str,
    token: str | None,
    root: Path = ROOT,
    env: dict[str, str] | None = None,
    release: dict | None = None,
    checksums: dict[str, str] | None = None,
    dry_run: bool = False,
    upload_assets: bool = True,
) -> list[dict]:
    env = env if env is not None else os.environ
    if repo.casefold() != REPO.casefold() or not re.fullmatch(r"v\d+\.\d+\.\d+", tag) or tag != f"v{version}":
        raise PublishError("expected a stable tag from the canonical Sitara repository")
    if release is not None and (release.get("draft") is not False or release.get("prerelease") is not False or release.get("tag_name") != tag):
        raise PublishError("release must be public, stable and match the requested tag")
    if release is None and not dry_run:
        raise PublishError("a verified release is required outside dry-run mode")
    stores = load_stores(root)["stores"]
    by_id = {s["id"]: s for s in stores}
    results: list[dict] = []
    created: dict[str, bytes] = {}

    # Validate release contents (when a release object was provided).
    asset_names: set[str] = set()
    asset_urls: dict[str, str] = {}
    if release is not None:
        for a in release.get("assets", []):
            asset_names.add(a["name"])
            asset_urls[a["name"]] = a.get("browser_download_url", "")
        missing = [p.format(tag=tag, version=version) for p in REQUIRED_ASSETS if p.format(tag=tag, version=version) not in asset_names]
    else:
        missing = []
    sums = checksums if checksums is not None else {}

    def release_url(name: str) -> str:
        if name in asset_urls:
            return asset_urls[name]
        return f"https://github.com/{repo}/releases/download/{tag}/{name}"

    # Generated channel artifacts.
    msi_name = f"Sitara-{version}.msi"
    jar_name = f"Sitara-linux-x64-{version}.jar"
    msi_sha = sums.get(msi_name)
    jar_sha = sums.get(jar_name)
    if msi_sha:
        created["sitara-scoop.json"] = build_scoop_manifest(version, release_url(msi_name), msi_sha).encode("utf-8")
        created[f"sitara.{version}.nupkg"] = build_chocolatey_nupkg(version, release_url(msi_name), msi_sha)
    if jar_sha:
        created["PKGBUILD"] = build_pkgbuild(version, release_url(jar_name), jar_sha).encode("utf-8")
        created["SRCINFO"] = build_srcinfo(version, release_url(jar_name), jar_sha).encode("utf-8")
        created["app.sitara.music.flathub.yml"] = build_flathub_manifest(root, version, jar_sha).encode("utf-8")

    upload_error = None
    if created and release is not None and upload_assets and not dry_run:
        try:
            for name, blob in created.items():
                upload_release_asset(repo, release, name, blob, token)
                for a in release.setdefault("assets", []):
                    if a["name"] == name:
                        a["browser_download_url"] = f"https://github.com/{repo}/releases/download/{tag}/{name}"
        except PublishError as e:
            upload_error = str(e)

    # Local manifest version parity (protects external submissions).
    from update_packaging import validate_all  # noqa: E402  (local module)

    parity_errors = [e for e in validate_all(root) if "version mismatch" in e]

    def mark(sid: str, status: str, detail: str, url: str | None = None):
        results.append(_result(by_id[sid], status, detail, url))

    for store in stores:
        sid = store["id"]
        tier = store.get("tier")
        secret = store.get("secret", "")
        value = env.get(secret, "") if secret else ""

        if sid == "izzyondroid":
            mark(sid, "manual", "initial listing requires human review of inclusion declarations; no issue submitted")
            continue

        if tier == "zero-gate":
            note = store.get("note", store.get("mode", ""))
            if sid == "scoop":
                if "sitara-scoop.json" in created:
                    detail = "sitara-scoop.json " + ("prepared locally" if dry_run or not upload_assets else "attached to release")
                    mark(sid, "prepared" if dry_run or not upload_assets else ("failed" if upload_error else "published"), detail if not upload_error else upload_error)
                elif release is None:
                    mark(sid, "prepared", "would generate sitara-scoop.json from the release MSI checksum")
                else:
                    mark(sid, "failed", "missing MSI checksum in release SHA256SUMS")
                continue
            mark(sid, "declared", note)
            continue

        if tier == "not-a-store":
            mark(sid, "not-applicable", store.get("note", "not a store"))
            continue

        if tier == "vendor-console":
            mark(sid, "manual", store.get("note", "requires vendor console account"))
            continue

        # A plan can describe channels without loading publishing credentials.
        if sid == "snap":
            if dry_run:
                mark(sid, "planned", "managed by .github/workflows/snap-publish.yml on release; no request sent")
            elif not value:
                mark(sid, "skipped-unconfigured", f"add secret {secret} to activate automatic Snap Store upload via snap-publish.yml")
            else:
                mark(sid, "declared", "published automatically by .github/workflows/snap-publish.yml on release")
            continue

        if dry_run:
            if sid == "aur" and "PKGBUILD" not in created:
                mark(sid, "failed" if release is not None else "planned", "missing Linux JAR checksum for PKGBUILD generation")
            elif sid == "chocolatey" and f"sitara.{version}.nupkg" not in created:
                mark(sid, "failed" if release is not None else "planned", "missing MSI checksum for package generation")
            else:
                mark(sid, "planned", f"would prepare or submit to {store.get('url', '')}; no request sent")
            continue
        if not value:
            mark(sid, "skipped-unconfigured", f"add secret {secret} to activate automatic submission")
            continue
        try:
            if upload_error and sid == "chocolatey":
                raise PublishError(f"nupkg upload failed: {upload_error}")
            if parity_errors:
                raise PublishError("manifest version mismatch: " + "; ".join(parity_errors))
            if sid == "winget":
                ver_dir = root / "packaging/winget/manifests/m/MuhibKarim/Sitara" / version
                files = {
                    f"manifests/m/MuhibKarim/Sitara/{version}/{p.name}": p.read_text(encoding="utf-8")
                    for p in sorted(ver_dir.glob("*.yaml"))
                }
                if len(files) != 3:
                    raise PublishError(f"expected 3 winget manifests in {ver_dir}, found {len(files)}")
                st, url = submit_github_pr(
                    "microsoft/winget-pkgs",
                    "master",
                    f"sitara-{version}",
                    files,
                    winget_pr_title(version, value),
                    winget_pr_body(version),
                    value,
                )
                mark(sid, st, f"winget-pkgs PR {st}", url)
            elif sid == "fdroid":
                recipe = (root / "packaging/fdroid/app.sitara.music.yml").read_text(encoding="utf-8")
                st, url = submit_gitlab_mr(
                    "fdroid/fdroiddata",
                    value,
                    "",
                    f"sitara-v{version}",
                    "metadata/app.sitara.music.yml",
                    recipe,
                    f"New app: Sitara ({version})",
                    f"Automated fdroiddata merge request for Sitara v{version} from {REPO}.",
                )
                mark(sid, st, f"fdroiddata MR {st}", url)
            elif sid == "aur":
                if "PKGBUILD" not in created or "SRCINFO" not in created:
                    raise PublishError("missing Linux JAR checksum for PKGBUILD generation")
                st, url = push_aur(version, created["PKGBUILD"].decode(), created["SRCINFO"].decode(), value)
                mark(sid, st, f"AUR package {st}", url)
            elif sid == "chocolatey":
                if f"sitara.{version}.nupkg" not in created:
                    raise PublishError("missing MSI checksum for nupkg generation")
                st, url = push_chocolatey(version, created[f"sitara.{version}.nupkg"], value)
                mark(sid, st, f"Chocolatey package {st}", url)
            else:
                mark(sid, "failed", f"no adapter implemented for {sid}")
        except PublishError as e:
            mark(sid, "failed", str(e)[:400])

    if missing:
        results.append({
            "id": "_release_assets",
            "name": "Release asset completeness",
            "platforms": "All 8 surfaces",
            "tier": "zero-gate",
            "status": "failed",
            "detail": "missing release assets: " + ", ".join(missing),
            "url": f"https://github.com/{repo}/releases/tag/{tag}",
            "secret": "",
        })
    return results


def main(argv: list[str] | None = None) -> int:
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument("--tag", default=os.environ.get("RELEASE_TAG") or os.environ.get("GITHUB_REF_NAME") or "")
    ap.add_argument("--version", default="")
    ap.add_argument("--repo", default=os.environ.get("GITHUB_REPOSITORY", REPO))
    ap.add_argument("--root", type=Path, default=ROOT)
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--no-upload", action="store_true")
    ap.add_argument("--verify-release", action="store_true")
    ap.add_argument("--summary", type=Path, default=None)
    ap.add_argument("--report", type=Path, default=None)
    args = ap.parse_args(argv)

    tag = args.tag or ""
    version = args.version or tag.lstrip("v")
    if not version:
        ap.error("--tag or --version is required")
    if not tag:
        tag = f"v{version}"
    token = os.environ.get("GITHUB_TOKEN") or os.environ.get("GH_TOKEN") or ""
    release = None
    sums: dict[str, str] = {}
    if args.verify_release:
        if not token:
            print("ERROR: --verify-release requires GITHUB_TOKEN", file=sys.stderr)
            return 2
        try:
            repo_meta = gh("GET", f"/repos/{REPO}", token)
            if repo_meta.get("private") is not False or repo_meta.get("full_name", "").casefold() != REPO.casefold() or args.repo.casefold() != REPO.casefold():
                raise PublishError("could not verify the canonical public release repository")
            release = gh("GET", f"/repos/{REPO}/releases/tags/{tag}", token)
            sums = download_checksums(args.repo, release, token)
        except PublishError as e:
            print(f"ERROR: could not inspect release {tag}: {e}", file=sys.stderr)
            return 2
    results = publish_all(
        version=version,
        tag=tag,
        repo=args.repo,
        token=token or None,
        root=args.root,
        release=release,
        checksums=sums,
        dry_run=args.dry_run,
        upload_assets=not args.no_upload,
    )
    summary = format_summary(results, tag)
    print(summary)
    if args.summary:
        with args.summary.open("a", encoding="utf-8") as fh:
            fh.write(summary)
    report_path = args.report or (args.root / "distribution-report.json")
    report_path.write_text(
        json.dumps({"tag": tag, "version": version, "results": results}, indent=2) + "\n",
        encoding="utf-8",
    )
    missing = sorted({r["secret"] for r in results if r["status"] == "skipped-unconfigured" and r.get("secret")})
    for secret in missing:
        print(f"::warning title=Store channel waiting for secret::{secret} is not configured; channel skipped.")
    failed = [r for r in results if r["status"] == "failed"]
    return 1 if failed else 0


if __name__ == "__main__":
    raise SystemExit(main())
