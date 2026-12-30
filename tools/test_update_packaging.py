import json
import shutil
import tempfile
import unittest
from pathlib import Path

import update_packaging as pkg


class UpdatePackagingTest(unittest.TestCase):
    def test_repo_packaging_manifests_validate(self):
        repo_root = Path(__file__).resolve().parent.parent
        self.assertEqual([], pkg.validate_all(repo_root))

    def test_sync_updates_versions_checksums_and_product_code(self):
        repo_root = Path(__file__).resolve().parent.parent
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            for rel in ("Casks", "packaging/winget", "packaging/flatpak", "packaging/fdroid", "fastlane", "site"):
                src = repo_root / rel
                dst = root / rel
                if src.is_dir():
                    shutil.copytree(src, dst)
            for rel in ("app/build.gradle.kts", "desktop/build.gradle.kts", "ios/project.yml", "rust/sitara-core/Cargo.toml", "docs/DISTRIBUTION.md", "tools/publish_stores.py", ".github/workflows/release.yml", "AGENTS.md", "README.md"):
                dst = root / rel
                dst.parent.mkdir(parents=True, exist_ok=True)
                shutil.copy2(repo_root / rel, dst)
            # Simulate source version bump before running packaging sync & validation.
            for rel, old_pat, new_val in (
                ("app/build.gradle.kts", 'versionName = "8.1.1"', 'versionName = "8.2.0"'),
                ("desktop/build.gradle.kts", 'packageVersion = "8.1.1"', 'packageVersion = "8.2.0"'),
                ("ios/project.yml", 'MARKETING_VERSION: "8.1.1"', 'MARKETING_VERSION: "8.2.0"'),
                ("rust/sitara-core/Cargo.toml", 'version = "8.1.1"', 'version = "8.2.0"'),
            ):
                p = root / rel
                p.write_text(p.read_text(encoding="utf-8").replace(old_pat, new_val), encoding="utf-8")
            # Only altstore & obtainium needed in site copy
            dmg_sha = "a" * 64
            msi_sha = "B" * 64
            jar_sha = "c" * 64
            pc = "{11111111-2222-3333-4444-555555555555}"
            pkg.sync_all(
                root,
                version="8.2.0",
                build_code="82",
                dmg_sha256=dmg_sha,
                msi_sha256=msi_sha,
                msi_product_code=pc,
                linux_jar_sha256=jar_sha,
                ipa_size=1700000,
                release_date="2026-12-20",
            )
            cask = (root / "Casks/sitara.rb").read_text(encoding="utf-8")
            self.assertIn('version "8.2.0"', cask)
            self.assertIn(f'sha256 "{dmg_sha}"', cask)
            wg_inst = (root / "packaging/winget/manifests/m/MuhibKarim/Sitara/8.2.0/MuhibKarim.Sitara.installer.yaml").read_text(encoding="utf-8")
            self.assertIn(f"InstallerSha256: {msi_sha.upper()}", wg_inst)
            self.assertIn(f"ProductCode: '{pc}'", wg_inst)
            fp_yml = (root / "packaging/flatpak/app.sitara.music.yml").read_text(encoding="utf-8")
            self.assertIn("Sitara-linux-x64-8.2.0.jar", fp_yml)
            self.assertIn(f"sha256: {jar_sha}", fp_yml)
            self.assertEqual([], pkg.validate_all(root))
            gradle = root / "app/build.gradle.kts"
            original = gradle.read_text(encoding="utf-8")
            for key in ("includeInApk", "includeInBundle"):
                with self.subTest(key=key):
                    gradle.write_text(original.replace(f"{key} = false", f"{key} = true"), encoding="utf-8")
                    self.assertIn(f"Android dependency metadata must set {key} = false once", pkg.validate_all(root))
            gradle.write_text(original, encoding="utf-8")



if __name__ == "__main__":
    unittest.main()
