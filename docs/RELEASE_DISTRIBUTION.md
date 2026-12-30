# Sitara release and distribution

This runbook applies to `muhib-karim/sitara`. A successful tag build, an upstream request in review, and a verified store listing are different milestones.

## Publish all

Use the normal `vMAJOR.MINOR.PATCH` stable tag procedure. [Release](../.github/workflows/release.yml) builds the Android, desktop and iOS release assets and publishes their checksum files on GitHub. Its store job runs after the build and release jobs. Keep release signing configured separately from optional vendor credentials.

For an existing release, do not retag or rerun the build merely to preview it. On the current default branch, the **Publish Stores** manual action is effectful; it may attach metadata or attempt submissions with configured credentials. Read-only manual workflow changes are under review in [PR #16](https://github.com/muhib-karim/sitara/pull/16). Until they land and pass, use the no-upload local checks below and check the vendor queues independently.

## Verified and pending channels

| Channel | Status |
| --- | --- |
| GitHub Releases | Canonical signed APK and platform assets plus checksum files. |
| Obtainium | Existing direct APK update source for GitHub Releases, not an external curated listing. |
| AltStore / SideStore | Existing direct feed for compatible sideloading. This is not an Apple App Store or AltStore PAL listing. |
| Project Homebrew tap and Scoop bucket | Dedicated auto-synced repos: [`muhib-karim/homebrew-sitara`](https://github.com/muhib-karim/homebrew-sitara) and [`muhib-karim/scoop-sitara`](https://github.com/muhib-karim/scoop-sitara), plus `Casks/sitara.rb` and release-attached `sitara-scoop.json`. |
| Komi | GitHub discovery, not a confirmed store listing. |
| WinGet | [PR #518455](https://github.com/microsoft/winget-pkgs/pull/518455) updated to `8.1.1` (CLA signed, validation passed; awaiting moderator clearing `Needs-Author-Feedback`). |
| Snap Store | Strict-confinement snap build + `.github/workflows/snap-publish.yml` ready; inert until `SNAPCRAFT_STORE_CREDENTIALS` is configured. |
| F-Droid / IzzyOnDroid | No confirmed listing. [Recipe cleanup #17](https://github.com/muhib-karim/sitara/pull/17) is under review. Do not claim a reproducible or accepted build before testing; the initial IzzyOnDroid request is manual. |
| MacUpdate | v8.1.0 submitted for standard review; not yet a verified public listing. |
| FlatPark | [Request #2560](https://github.com/flatpark/flatpark/issues/2560) is pending, not a listing. Verify acceptance before relying on tokenless refresh. |
| Other vendor stores | A recipe or a credential name does not establish eligibility, enrollment or publication. Do not configure paid, identity-verified, or disallowed automated publishing. |

## Credentials and package evidence

Keep application signing material and any vendor credentials in this repo's Actions secrets, using only the authorized publishing account. The release workflow currently references `FDROID_GITLAB_TOKEN`, `WINGET_GITHUB_TOKEN`, `AUR_SSH_PRIVATE_KEY`, and `CHOCO_API_KEY`; the current manual publisher also references `CODEBERG_TOKEN`. Don't configure a secret simply because the YAML lists it. Never reuse credential values between repos, enter them in dispatch inputs, or print them in logs.

The release job can prepare Scoop, Arch, and Chocolatey recipes or artifacts. An attached recipe or package is not a submitted or published store version. The run's `distribution-report.json` and each vendor queue record separate facts. Stop on a hash mismatch, unclear publisher identity, missing permission, or failed package QA.

## Local checks

```bash
python3 tools/update_packaging.py --validate
python3 -m unittest discover -s tools -p 'test_*.py'
python3 tools/publish_stores.py --tag v8.1.1 --version 8.1.1 \
  --verify-release --dry-run --no-upload
```

Use release checksums to verify the bytes separately if the currently checked out publisher skips validation during a dry run. Use the exact tag, never an implicit latest release.
