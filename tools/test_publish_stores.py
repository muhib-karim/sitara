import io
import json
import unittest
import zipfile
from pathlib import Path

import publish_stores as ps

ROOT = Path(__file__).resolve().parent.parent


class PublishStoresTest(unittest.TestCase):
    def test_parse_checksums_handles_binary_star_and_spaces(self):
        text = (
            "3506caeb0e09dd3aa6aba9ff2260af672bee3fa46d0c0cd95c34a62db9d44d28  sitara-v8.1.0.apk\n"
            "cd093c7916e39941486f4fe9be3965ad0861e4757d8b97efb88bc12716b6bb80 *Sitara-8.1.0.msi\n"
            "\n"
        )
        sums = ps.parse_checksums(text)
        self.assertEqual(sums["sitara-v8.1.0.apk"], "3506caeb0e09dd3aa6aba9ff2260af672bee3fa46d0c0cd95c34a62db9d44d28")
        self.assertEqual(sums["Sitara-8.1.0.msi"], "cd093c7916e39941486f4fe9be3965ad0861e4757d8b97efb88bc12716b6bb80")

    def test_scoop_manifest_is_valid_json_with_msi_checksum(self):
        msi_sha = "b" * 64
        url = "https://github.com/muhib-karim/sitara/releases/download/v8.2.0/Sitara-8.2.0.msi"
        manifest = json.loads(ps.build_scoop_manifest("8.2.0", url, msi_sha))
        self.assertEqual(manifest["version"], "8.2.0")
        self.assertEqual(manifest["architecture"]["64bit"]["url"], url)
        self.assertEqual(manifest["architecture"]["64bit"]["hash"], msi_sha)
        self.assertEqual(manifest["checkver"]["github"], "https://github.com/muhib-karim/sitara")
        self.assertIn("$version", manifest["autoupdate"]["architecture"]["64bit"]["url"])

    def test_pkgbuild_and_srcinfo_match_release_jar(self):
        jar_sha = "c" * 64
        url = "https://github.com/muhib-karim/sitara/releases/download/v8.2.0/Sitara-linux-x64-8.2.0.jar"
        pkgbuild = ps.build_pkgbuild("8.2.0", url, jar_sha)
        srcinfo = ps.build_srcinfo("8.2.0", url, jar_sha)
        self.assertIn('license=(\'GPL-3.0-or-later\')', pkgbuild)
        self.assertIn(jar_sha, pkgbuild)
        self.assertIn(url, pkgbuild)
        self.assertIn("pkgver = 8.2.0", srcinfo)
        self.assertIn(f"sha256sums = {jar_sha}", srcinfo)
        self.assertIn(f"source = sitara-8.2.0.jar::{url}", srcinfo)

    def test_chocolatey_nupkg_contains_manifest_and_scripts(self):
        msi_sha = "d" * 64
        url = "https://github.com/muhib-karim/sitara/releases/download/v8.2.0/Sitara-8.2.0.msi"
        blob = ps.build_chocolatey_nupkg("8.2.0", url, msi_sha)
        with zipfile.ZipFile(io.BytesIO(blob)) as zf:
            names = set(zf.namelist())
            self.assertIn("sitara.nuspec", names)
            self.assertIn("tools/chocolateyInstall.ps1", names)
            self.assertIn("tools/chocolateyUninstall.ps1", names)
            nuspec = zf.read("sitara.nuspec").decode()
            install = zf.read("tools/chocolateyInstall.ps1").decode()
        self.assertIn("<id>sitara</id>", nuspec)
        self.assertIn("<version>8.2.0</version>", nuspec)
        self.assertIn(url, install)
        self.assertIn(msi_sha, install)
        self.assertIn("Install-ChocolateyPackage", install)

    def test_flathub_manifest_has_no_local_paths_and_pins_remote_sources(self):
        manifest = ps.build_flathub_manifest(ROOT, "8.1.0", "e" * 64)
        self.assertNotIn("path:", manifest)
        self.assertIn(
            "https://raw.githubusercontent.com/muhib-karim/sitara/v8.1.0/packaging/flatpak/app.sitara.music.desktop",
            manifest,
        )
        self.assertIn("sha256: " + "e" * 64, manifest)
        self.assertIn("/usr/lib/sdk/openjdk21/install.sh", manifest)
        self.assertIn("https://github.com/muhib-karim/sitara/releases/download/v8.1.0/Sitara-linux-x64-8.1.0.jar", manifest)

    def test_summary_lists_results_and_missing_secrets(self):
        stores = ps.load_stores(ROOT)["stores"]
        by_id = {s["id"]: s for s in stores}
        results = [
            ps._result(by_id["fdroid"], "skipped-unconfigured", "add secret FDROID_GITLAB_TOKEN"),
            ps._result(by_id["github-releases"], "live", "published"),
        ]
        summary = ps.format_summary(results, "v8.1.0")
        self.assertIn("Multi-store distribution — v8.1.0", summary)
        self.assertIn("FDROID_GITLAB_TOKEN", summary)
        self.assertIn("failed: 0", summary)

    def test_stores_registry_covers_all_channels_and_tiers(self):
        data = ps.load_stores(ROOT)
        ids = {s["id"] for s in data["stores"]}
        required = {
            "github-releases", "obtainium", "komi", "altstore", "homebrew", "scoop",
            "winget", "fdroid", "izzyondroid", "flathub", "aur", "chocolatey", "morphe",
        }
        self.assertTrue(required <= ids, required - ids)
        allowed = {"zero-gate", "auto-secret", "vendor-console", "not-a-store"}
        self.assertTrue({s["tier"] for s in data["stores"]} <= allowed)
        self.assertEqual(len(ids), len(data["stores"]), "store ids must be unique")
        self.assertEqual(by_tier(data, "not-a-store"), {"morphe"})

    def test_publish_all_dry_run_without_secrets_has_no_failures(self):
        results = ps.publish_all(
            version="8.1.0", tag="v8.1.0", repo=ps.REPO, token=None,
            root=ROOT, env={}, release=None, checksums={}, dry_run=True,
        )
        failed = [r for r in results if r["status"] == "failed"]
        self.assertEqual(failed, [])
        status = {r["id"]: r["status"] for r in results}
        self.assertEqual(status["github-releases"], "live")
        self.assertEqual(status["komi"], "live")
        self.assertEqual(status["obtainium"], "live")
        self.assertEqual(status["altstore"], "live")
        self.assertEqual(status["morphe"], "not-applicable")
        self.assertEqual(status["flathub"], "manual")
        self.assertEqual(status["fdroid"], "skipped-unconfigured")
        self.assertEqual(status["winget"], "skipped-unconfigured")

    def test_publish_all_dry_run_with_all_secrets_prepares_every_auto_channel(self):
        env = {name: "x" for name in ps.SECRET_NAMES}
        results = ps.publish_all(
            version="8.1.0", tag="v8.1.0", repo=ps.REPO, token=None,
            root=ROOT, env=env, release=None, checksums={}, dry_run=True,
        )
        status = {r["id"]: r["status"] for r in results}
        for sid in ("winget", "fdroid", "izzyondroid", "aur", "chocolatey", "homebrew"):
            self.assertEqual(status[sid], "prepared", sid)
        self.assertEqual([r for r in results if r["status"] == "failed"], [])


def by_tier(data, tier):
    return {s["id"] for s in data["stores"] if s["tier"] == tier}


if __name__ == "__main__":
    unittest.main()
