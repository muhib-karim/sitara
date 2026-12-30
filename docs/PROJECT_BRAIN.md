# Sitara — Project Brain & Session Handoff

> Single source of truth for continuing work on `muhib-karim/sitara` from any machine or agent session. Loaded automatically via `CLAUDE.md` and `AGENTS.md`.

## Current State (2026-12-30)

- **Active version**: **Sitara v8.1.1** (synced across all 8 surfaces, packaging manifests, `rust/sitara-core/Cargo.lock`, adaptive brand kit, and uniform `28px` high-contrast badges; fixes Linux DEB `ffmpeg` exec bit, iOS `SignalPathSheet` Pure Direct toggle 15 Hz re-render jitter, and `Cargo.lock` `--locked` builds; adds `muhib-karim/homebrew-sitara` tap, `muhib-karim/scoop-sitara` bucket, and `snap-publish.yml` tracking in `site/stores.json`).
  - **Release distribution rule (mandatory)**: every `v*` tag runs `Release` → `publish-stores` (`tools/publish_stores.py`, re-runnable via the `Publish Stores` workflow) and fans out to every channel registered in `site/stores.json` per `docs/DISTRIBUTION.md`: GitHub Releases, Pages AltStore/Obtainium feeds (plus 1-tap Obtainium redirect), dedicated auto-synced `homebrew-sitara` tap & `scoop-sitara` bucket, release-attached Scoop manifest, Komi Store discovery (zero-gate), plus automatic F-Droid MR, WinGet PR (`#518455`), AUR push, Chocolatey push, and Snap publish (`snap-publish.yml`) once their repo secrets exist.
  - **Native iOS & iPadOS (`ios/`)**: Swift 5.9 + SwiftUI + Metal `AtmosphereShader` + hybrid `AVAudioEngine` / `AVPlayer`, `MARKETING_VERSION = 8.1.1`, `CURRENT_PROJECT_VERSION = 82`, isolated `SignalTelemetryCaption` view preventing 15 Hz `SignalPathSheet` re-renders, `SitaraCore.xcframework` (`aarch64-apple-ios` + `aarch64-apple-ios-sim` via module `SitaraCoreFFI`).
  - **Android & Android TV (`app/`)**: `versionName = "8.1.1"`, `versionCode = 82` (`app/build.gradle.kts`), **signed** APK v2/v3 with `dependenciesInfo.includeInApk = false`, 16KB-aligned JNI (`arm64-v8a`, `x86_64`, `armeabi-v7a`), Fastlane metadata (`changelogs/82.txt`), `site/obtainium.json`, and 204 Roborazzi pixel baselines.
  - **Desktop & Big-Picture TV Mode (`desktop/`)**: `packageVersion = "8.1.1"` (`desktop/build.gradle.kts`, `DesktopStore.APP_VERSION = "8.1.1"`), bundled runnable `ffmpeg` (Linux DEB `0755`, macOS arm64 static) & `mpv.exe` (Windows).
  - **Homepage, Web Studio PWA & Smart TV Web (`site/`)**: `CACHE_NAME = "sitara-studio-v15"` (`site/studio/sw.js`), OS-aware `#downloads` hub + 1-tap Obtainium redirect + `homebrew-sitara`/`scoop-sitara` + adaptive `<picture>` brand plates (`stores-banner`, `poster`, `benchmarks`, `social-preview.png`).
  - **Rust Core (`rust/sitara-core`)**: `version = "8.1.1"` (`Cargo.toml` / cleaned `Cargo.lock` matching `--locked` builds), C-ABI, JNI, and SIMD128 WASM.
- **Design System**: Canonical specification in [`DESIGN.md`](../DESIGN.md) (`Carbon Studio` darkroom `#0E0F12` / `#131417` / `#181A1F` + `Archival Gallery Paper` `#FBF9F5` / `#F3F1EC` / `#FFFFFF` + Starlight Gold `#F6CA70` / `#F5B841` / `#A86416` + Pure Emerald `#22C58B` / `#15803D`, `emil-design-eng` `0.97` press feedback, sentence-case UI copy, zero AI slop).
- **GitHub repository**: `https://github.com/muhib-karim/sitara` (**Public**, default branch `main`, GPL-3.0)
- **Live URLs**:
  - Homepage: `https://muhib-karim.github.io/sitara/`
  - Web Studio PWA: `https://muhib-karim.github.io/sitara/studio/`
  - Smart TV 10-Foot Web App: `https://muhib-karim.github.io/sitara/tv/`
  - AltStore / SideStore Source: `https://muhib-karim.github.io/sitara/altstore.json`
  - Store registry: `https://muhib-karim.github.io/sitara/stores.json` · Rule: [DISTRIBUTION.md](DISTRIBUTION.md)

## Cloud Verification Ledger (v7.0.0)

- **Fast Anything Benchmarks (`sitara-fast-anything` · Colab Xeon 2.20 GHz · Binaryen v134 `-O4` SIMD)**:
  - `cargo test --release`: `17/17` PASS (`0.18s`); `--features wasm`: `18/18` PASS (`0.15s`; `palette_oklch_roundtrip_aa_contrast_and_speed` passes `< 100 µs`).
  - `node rust/sitara-core/bench/bench_parity.mjs`: `PARITY_OK` (`wasm-node` and `SITARA_FORCE_JS=1`).
  - 10k Fuzzy Search (`CSR` WASM vs JS linear): `42,428.43 µs -> 5.89 µs` (**`7,203.55×`**).
  - 100k 3-Gram Search (`CSR` WASM vs linear): `19,526.85 µs -> 6.44 µs` (**`3,030.61×`**).
  - 48×48 OKLCH Palette (`const` sRGB LUT + `1-NR` `cbrt`): `1,283.83 µs` JS / `122.13 µs` v6 -> **`36.81 µs`** (**`34.9×` vs JS · `3.32×` vs v6**).
  - TTML 200-line zero-copy byte parse: `1,232.89 µs` v6 -> **`682.58 µs`** (`1.81×` vs v6, `1.50×` vs JS).
  - LRC 400-line byte parse: `1,167.09 µs -> 968.31 µs` (`1.21×`).
  - 32×256-pt FFT + LUFS + Beat: `1,309.25 µs` JS -> **`659.88 µs`** (`1.98×` vs JS); Active-line binary search `0.24 µs` JS / `0.45 µs` WASM; Bangla translit `6.28 µs`.
  - WASM size (`wasm-opt -O4 --enable-simd`): `362,071 B -> 317,250 B`.
- **Colab Gradle, Kotlin, Web & Visual QA (`sitara-gradle-qa`)**:
  - `:core:common:test`, `:core:designsystem:testDebugUnitTest`, `:feature:player:testDebugUnitTest`, `:desktop:test` ALL PASS.
  - `:desktop:runDesktopUxAgent`: `10/10` journeys, `0` findings, `jni=Rust Native SIMD`.
  - `:desktop:renderDesktopScreenshots`: `7/7` HiDPI `2880x1800` PNGs.
  - Playwright `_site/` Web & TV audit: `console_errors=0`, `page_errors=0`, `failed_reqs=0`, `overflow=0`, `backend=wasm-web`.
- **GitHub Actions CI & UX Agents**:
  - `Secret scan` (`gitleaks.yml`), `CI` (`ci.yml`: `ktlint`, JS checks, unit tests, 204 Roborazzi baselines, Android + Desktop builds, `macos-15` Rust XCFramework + `14/14` `SitaraCoreTests` + `Sitara-unsigned.ipa`), `End-User Agent Testing` (`end-user-agents.yml`: Desktop, Web, Studio, Smart TV, Android Phone/Tablet/TV, iOS iPhone & iPadOS), `Deploy GitHub Pages` (`pages.yml`), and `Release` (`release.yml`). See [REPORT_v700.md](reports/REPORT_v700.md).

## Design & Engineering Invariants (Do Not Regress)

- **Strict Cloud-Only Execution**: Never run `gradle`, `ktlint`, `cargo`, `wasm-pack`, `node --check`, `playwright`, `xcodebuild`, or browsers locally; run builds/tests exclusively on Colab (`--timeout 600`) or GitHub Actions.
- **iOS Build & XCUITest Guards**: Keep `CARGO_PROFILE_RELEASE_LTO=false` and `RUSTFLAGS="-C embed-bitcode=no"` in `ios/scripts/build-rust-xcframework.sh`; never add `SitaraCoreFFI` header search paths to `SitaraTests` in `ios/project.yml` (prevents module redefinition); keep explicit `TEST_HOST`, `ARCHS[sdk=iphonesimulator*]=arm64`, and `--uitest-offline=1` Metal bypass during XCUITest.
- **Carbon Studio & Archival Paper (`DESIGN.md`)**: Dark `#0E0F12` / `#131417` / `#181A1F` (`#2B2E36` hairlines, Starlight Gold `#F6CA70`/`#F5B841`, Pure Emerald `#22C58B`), Light `#FBF9F5` / `#F3F1EC` / `#FFFFFF` (`#E5E2DA` hairlines, `#874B00`/`#A86416` ink-gold, `#15803D` emerald), `>= 4.5:1` WCAG AA contrast, sentence-case UI copy.
- **Equalizer & Touch Constraints**: Keep Android vertical EQ `Fader` at `Modifier.height(140.dp)`, iOS `CarbonToggleRow` with `.labelsHidden()` (`>= 51x44 pt`), iPhone dock safe-area clearance, Desktop `EqualizerCurveCanvas` (`(i + 0.5f) / BAND_COUNT`) matched to fader column centers (`1.1f` + `17.dp` + `10f`), and Desktop TV `64.dp`/`48.dp` 5% overscan margins with `DesktopColors.StarlightGold` focus rings.
- **Binaryen / Room Schema Safety**: Never optimize WASM with Binaryen `< v122` (and always pass `-- --features wasm`); never mutate `core/data/schemas/*.json`; bump `site/studio/sw.js` `CACHE_NAME` (`sitara-studio-v11`+) whenever Studio static assets change.

## Session Log

- `2026-10-26`: `v1.0.0` released (`f3b69de`, Android APK).
- `2026-12-07`: `v3.0.0` APEX released across Android, Desktop, and Web Studio.
- `2026-12-15` – `2026-12-16`: `v4.0.0` – `v6.0.0` shipped Carbon Studio, Android TV Leanback, Desktop Big-Picture TV, Smart TV Web (`site/tv/`), Rust SIMD/JNI, Public GPL-3.0 launch, and GitHub Actions autonomous UX testing (`50137987726`).
- `2026-12-17` – `2026-12-18`: **Sitara v7.0.0** — Added Native iOS & iPadOS flagship (`ios/Sitara`, `SitaraCore.xcframework` via C-ABI, AltStore source), published canonical [`DESIGN.md`](../DESIGN.md), applied **Fast Anything** & **Ponytail** optimization across iOS (`−48.8%`), Desktop/TV/Player (`−31.6%`), Web/TV JS (`−36.7%`), and Rust core (`−29.5%`; `7,203.55×` 10k WASM search, `36.81 µs` OKLCH palette), built visual SVG+PNG Brand Kit (`docs/assets/brand/`), and completed cloud Visual Critic verification + CI/Release rollout.
- `2026-12-18`: **`perf/lean-fast-core` Compaction & Verification** — Cut editable codebase by **`52.2%`** (`68,509L / 353f -> 32,727L / 168f`) across Kotlin tests (`−72.8%`), UX agents (`−67.7%`), Desktop (`−65.8%`), iOS (`−60.0%`), Python tools (`−58.8%`), Web (`−43.2%`), Rust (`−40.9%`), and Kotlin prod (`−23.4%`); passed Colab `ktlint` (`0` errors), full `gradle test`, `:app:verifyRoborazziDebug` (`204/204`), `:app:assembleDebug`, `:benchmark:assembleBenchmark`, `:desktop:runDesktopUxAgent` (`10/10` / `0` findings / `Rust Native SIMD`), `bench_parity.mjs` (`PARITY_OK`), and `tools/` (`43/43` unittests). See [REPORT_v800_PERF_LEAN.md](reports/REPORT_v800_PERF_LEAN.md).
- `2026-12-27`: **Every release, everywhere, automatically** — Added `tools/publish_stores.py` + `tools/test_publish_stores.py`, `site/stores.json`, `docs/DISTRIBUTION.md`, the `publish-stores` job in `release.yml`, and the `Publish Stores` `workflow_dispatch` workflow. Added the `#distribution-banner` ribbon and `#stores` channel grid to the homepage, the README distribution banner + channel matrix, the mandatory **Release distribution rule** in `AGENTS.md`, and repo description/topics updates. Clarified that Obtainium and Komi Store are live, Morphe is a patcher (not a store), and token-gated stores auto-submit when their secrets exist.
- `2026-12-30`: **Audit, v8.1.1 parity, iOS fix, `Cargo.lock` repair, store repos & brand upgrade** — Isolated 15 Hz `telemetry.lufs` in `SignalPathSheet` + stabilized `CarbonToggleRow`, cleaned orphaned `serde` entries from `rust/sitara-core/Cargo.lock`, synced full `v8.1.1` parity across all manifests/code/web (`sitara-studio-v15`), hardened `tools/update_packaging.py --validate`, created `muhib-karim/homebrew-sitara` & `muhib-karim/scoop-sitara` hourly-synced repos, updated WinGet PR `#518455` & FlatPark `#2560`, and upgraded two-tone logo, adaptive dark/light posters/banners, `social-preview.png`, and uniform `28px` high-contrast badges.
