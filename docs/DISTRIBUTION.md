# Sitara Distribution — Every release, everywhere, automatically

> **Release distribution rule (mandatory).** Every `v*` tag push runs the full
> `Release` workflow (Android APK + SLSA, iOS IPA, Desktop DMG/MSI/DEB, SDKs),
> and its final `publish-stores` job runs `tools/publish_stores.py` to fan the
> release out to **every** channel in this document. Zero-config channels
> publish from the tag push itself; token-gated channels submit automatically
> the moment their repository secret exists; unconfigured channels are reported
> by secret name in the run summary — never skipped silently. A release is not
> considered complete until `publish-stores` is green.
>
> Re-run the fan-out for any existing tag:
> `gh workflow run publish-stores.yml -f tag=v8.1.1` (or Actions → **Publish
> Stores** → Run workflow).

Machine-readable source of truth: [`site/stores.json`](../site/stores.json) (rendered on the
[homepage](https://muhib-karim.github.io/sitara/#stores) and validated by
`tools/update_packaging.py --validate`).

## Can releases be published to Obtainium, Komi, and Morphe?

| Service | Verdict | How Sitara ships there |
| --- | --- | --- |
| **Obtainium** | **Yes — live** | Obtainium is an open-source Android installer that follows GitHub Releases directly. Use the [one-tap Obtainium redirect](https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22app.sitara.music%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fmuhib-karim%2Fsitara%22%2C%22author%22%3A%22muhib-karim%22%2C%22name%22%3A%22Sitara%22%2C%22additionalSettings%22%3A%22%7B%5C%22apkFilterRegEx%5C%22%3A%5C%22sitara-v.%2A%5C%5C%5C%5C.apk%24%5C%22%7D%22%7D) or add [`https://muhib-karim.github.io/sitara/obtainium.json`](https://muhib-karim.github.io/sitara/obtainium.json) once; it matches `sitara-v*.apk` on every release and auto-updates. |
| **Komi Store** (formerly GitHub Store) | **Yes — live / discoverable** | [Komi Store](https://komistore.app/) indexes GitHub releases with installable binaries (APK, EXE/MSI, DMG, AppImage/DEB) and ranks them per platform. Sitara publishes named APK/MSI/DMG/DEB assets and app-store topics on every release; no catalogue submission is needed. |
| **Morphe** | **Not a store** | [Morphe](https://morphe.software/) is an Android bytecode patcher for YouTube, YouTube Music, and Reddit — it does not distribute third-party apps. There is nothing to publish there; Sitara's signed APK already ships direct, via Obtainium, Komi, F-Droid, and IzzyOnDroid. (**Morphe Video Browser** on the App Store is an unrelated closed browser.) |

## Tier 1 — Zero-gate channels (publish from every tag push, no secrets)

| Channel | Platforms | What the release job does |
| --- | --- | --- |
| **GitHub Releases** | All 8 surfaces | Signed APK (v2/v3), unsigned IPA, DMG, MSI, DEB, portable JARs, Rust SDK bundles, `SHA256SUMS*`, SLSA build provenance. |
| **GitHub Pages** | All | Deploys `site/`: homepage, Web Studio PWA, Smart TV Web, `altstore.json`, `obtainium.json`, `stores.json`. |
| **AltStore / SideStore** | iOS · iPadOS | `site/altstore.json` is the AltStore source JSON consumed by AltStore, SideStore, and compatible sideloaders. |
| **Obtainium** | Android | `site/obtainium.json` + `sitara-v<ver>.apk` release asset. |
| **Komi Store** | Android · Windows · macOS · Linux | Indexed from GitHub Releases (named binaries + repo topics). |
| **Homebrew Tap** | macOS | Dedicated auto-synced tap [`muhib-karim/homebrew-sitara`](https://github.com/muhib-karim/homebrew-sitara) updates `Casks/sitara.rb` hourly from the latest DMG SHA-256 (`brew tap muhib-karim/sitara && brew install --cask sitara`). Official `homebrew-cask` requires Apple Developer ID notarization and 225+ stars first. |
| **Scoop Bucket** | Windows | Dedicated auto-synced bucket [`muhib-karim/scoop-sitara`](https://github.com/muhib-karim/scoop-sitara) updates `bucket/sitara.json` hourly (`scoop bucket add sitara https://github.com/muhib-karim/scoop-sitara && scoop install sitara`), and `publish-stores` also attaches `sitara-scoop.json` to every release. |

## Tier 2 — Auto-submit channels (one secret → automatic on every release)

`tools/publish_stores.py` opens/updates the upstream submission on each release,
and is idempotent (an existing open PR/MR/issue is reported, not duplicated).

| Channel | Platforms | Secret | Automatic action |
| --- | --- | --- | --- |
| **F-Droid** | Android | `FDROID_GITLAB_TOKEN` | GitLab MR to `fdroid/fdroiddata` adding `metadata/app.sitara.music.yml` from `packaging/fdroid/app.sitara.music.yml`. |
| **IzzyOnDroid** | Android | `CODEBERG_TOKEN` | Codeberg issue `[AppRequest] Sitara` on `IzzyOnDroid/repodata` (inclusion is handled on Codeberg). |
| **WinGet** | Windows | `WINGET_GITHUB_TOKEN` | GitHub PR to `microsoft/winget-pkgs` with the 3 manifests from `packaging/winget/`. |
| **AUR** | Linux | `AUR_SSH_PRIVATE_KEY` | Generates `PKGBUILD` + `.SRCINFO` from the release JAR SHA-256, attaches them to the release, and pushes `aur.archlinux.org/sitara.git`. |
| **Chocolatey** | Windows | `CHOCO_API_KEY` | Builds `sitara.<ver>.nupkg` from the MSI, attaches it to the release, and pushes to `community.chocolatey.org`. |
| **Snap Store** | Linux | `SNAPCRAFT_STORE_CREDENTIALS` | Dedicated `.github/workflows/snap-publish.yml` builds and publishes the strict-confinement snap on every release. |

Secrets required by the GitHub PR adapters must belong to a GitHub user that can
fork `microsoft/winget-pkgs`
(fine-grained PAT with `public_repo` scope; `GITHUB_TOKEN` only reaches this repo).

## Tier 3 — Vendor consoles (account onboarding required, listed as `manual`)

| Channel | Platforms | Why manual |
| --- | --- | --- |
| **Snap Store** | Linux | Snapcraft store account + snap build/review. |
| **Flathub** | Linux | Flathub's submission policy requires a human-authored PR, the Flathub submission checklist, and a Linux Flatpak video; AI-automated PRs are closed by their submission checker. `publish-stores` attaches a ready `app.sitara.music.flathub.yml` manifest to every release. |
| **Homebrew Cask** | macOS | Official `homebrew-cask` requires Apple Developer ID notarization of the DMG and repository notability (225+ stars, 90+ forks/watchers); the project tap (`Casks/sitara.rb`) is live meanwhile. |
| **Google Play** | Android | Play Console developer account, AAB, review (Fastlane metadata already committed). |
| **App Store / TestFlight** | iOS · iPadOS | Paid Apple Developer Program + signing certificate/profile. |
| **Amazon Appstore** | Android · Fire TV | Amazon Developer Console submission. |
| **Samsung Galaxy Store** | Android | Galaxy Store Seller Portal submission. |
| **Huawei AppGallery** | Android | AppGallery Connect submission. |

These are reported in the run summary as `manual`, never as failures. The
signed APK/IPA already ships from Tier 1 while console onboarding is pending.

## Artifacts produced per release

`publish-stores` attaches or regenerates:

- `sitara-scoop.json` — Scoop manifest (MSI URL + SHA-256, `checkver` + `autoupdate`).
- `PKGBUILD` / `SRCINFO` — Arch Linux package for the portable JAR.
- `sitara.<ver>.nupkg` — Chocolatey package (MSI installer + checksum).
- `distribution-report.json` — per-channel status report (uploaded as a workflow artifact and appended to the Actions step summary).

## Verification

```bash
python3 tools/update_packaging.py --validate      # manifests + stores.json + rule wiring
python3 -m unittest discover -s tools -p 'test_*.py'
python3 tools/publish_stores.py --tag v8.1.1 --version 8.1.1 \
  --verify-release --dry-run --no-upload          # checks release assets + reports channels
```

Release CI runs `python3 tools/publish_stores.py --tag "$GITHUB_REF_NAME" --verify-release --summary "$GITHUB_STEP_SUMMARY"`
in the `publish-stores` job after `release`, `release-desktop`, and `release-ios`.
