# AGENTS.md — project rules for coding agents (Antigravity, Claude Code, Codex, others)

## Project
- What it is: **Sitara v8.1.1**, a public open-source (`GPL-3.0`), eight-surface music studio across **Native iOS & iPadOS** (`ios/`, Swift 5.9 + Metal + `SitaraCoreFFI`), **Android Phone/Tablet/Auto** (`:app`), **Android TV Leanback** (`SitaraTvActivity`), **Desktop (macOS, Windows, Linux)** + **Big-Picture TV Mode** (`DesktopTvMode`), **Homepage** (`site/`), **WebGL2 Web Studio PWA** (`site/studio/`), and **Smart TV 10-Foot Web App** (`site/tv/`), governed by [`DESIGN.md`](DESIGN.md) (Carbon Studio & Archival Gallery Paper) and accelerated by `rust/sitara-core` (C-ABI, JNI, SIMD128 WASM).
- Stack:
  - **Native iOS & iPadOS (`ios/`)**: Swift 5.9, SwiftUI, Metal `AtmosphereShader.metal`, zero-alloc 15 Hz `AVAudioEngine` tap, `SitaraCore.xcframework` (`aarch64-apple-ios` + `aarch64-apple-ios-sim`), XcodeGen (`ios/project.yml`), iOS 17.0+, `MARKETING_VERSION: 8.1.1`, `CURRENT_PROJECT_VERSION: 82`, AltStore feed (`site/altstore.json`).
  - **Android & Android TV**: Kotlin 2.4, Jetpack Compose, Material 3, Media3 1.10, Room (schemas 1..9), DataStore, Haze + API 33+ AGSL shaders (`gradle/libs.versions.toml`, Gradle 9.8.1, JDK 21, Android SDK 36/37, `versionCode = 82`, `versionName = "8.1.1"`), plus `SitaraTvShell` Leanback D-Pad interface and 16KB-aligned JNI `.so` (`arm64-v8a`, `x86_64`) + `armeabi-v7a`.
  - **Desktop (`:desktop`)**: Compose Multiplatform Desktop (`packageVersion = "8.1.1"`, `DesktopStore.APP_VERSION = "8.1.1"`, Skiko GPU + SkSL shaders, pure-Skia poster exporter, `DesktopTvMode` living-room TV mode), `mpv` JSON-IPC (Unix socket + Windows named pipe) with `ffplay`/`vlc` fallback, Discord Rich Presence (`DesktopDiscordRpc`), `DesktopSponsorBlock`, JVM 17 target.
  - **Web (`site/`, `site/studio/`, `site/tv/`)**: Carbon Studio Homepage (`site/app.js`, `site/styles.css`, OS-aware Download Hub), installable WebGL2 (`#version 300 es`) & Web Audio Studio PWA (`sitara-studio-v15`, zero build step) + `site/tv/` 10-foot D-Pad & Gamepad TV Web App, self-hosted `Inter` WOFF2 fonts (`699,980 B`) + **`262,573 B`** Binaryen v134 `-O4 --enable-simd` WASM (`site/studio/pkg/`).
  - **Native Core (`rust/sitara-core`, `version = "8.1.1"`)**: Rust core compiling to Apple `SitaraCore.xcframework` (`CARGO_PROFILE_RELEASE_LTO=false`, `RUSTFLAGS="-C embed-bitcode=no"` for Xcode 16.4 LLVM compatibility), Android JNI (16KB page alignment), Desktop JNI (`Linux x86_64`, `Windows x86_64`, `macOS`), C-ABI (`include/sitara_core.h`), and SIMD128 WASM (`-- --features wasm`).

## Commands
- Android, Desktop & Kotlin lint (CI / Colab cloud runner — JDK 21, Gradle 9.8.1, Android SDK 36/37):
  - `ktlint` (v1.8.0): `ktlint desktop/src/**/*.kt app/src/main/kotlin/app/sitara/music/tv/SitaraTvShell.kt feature/player/src/**/*.kt`
  - `gradle :core:common:test :core:designsystem:testDebugUnitTest :feature:player:testDebugUnitTest :desktop:test`
  - `gradle :app:verifyRoborazziDebug` (`204` baselines in `app/src/test/screenshots/`; refresh ONLY on CI `ubuntu-24.04` via `.github/workflows/screenshots.yml`)
  - `gradle :desktop:renderDesktopScreenshots -PscreenshotDir=<dir>` & `gradle :desktop:runDesktopUxAgent`
- Native iOS & iPadOS (macOS 15 CI runner):
  - `bash ios/scripts/build-rust-xcframework.sh` (preserve `CARGO_PROFILE_RELEASE_LTO=false` & `RUSTFLAGS="-C embed-bitcode=no"`)
  - `xcodegen generate --spec ios/project.yml --project ios` (do NOT add `SitaraCoreFFI` header search paths to `SitaraTests` target)
- Rust & Web checks:
  - `cargo test --manifest-path rust/sitara-core/Cargo.toml --release` & `--features wasm`
  - `wasm-pack build rust/sitara-core --release --target web --out-dir site/studio/pkg -- --features wasm` followed by `wasm-opt >= v122 -O4 --enable-simd ...`
  - `node --check` on all 8 JS files (`site/*.js`, `site/studio/*.js`, `site/tv/*.js`)
  - `node rust/sitara-core/bench/bench_parity.mjs` (both default `wasm-node` and `SITARA_FORCE_JS=1`)
- Workflows: `ci.yml`, `end-user-agents.yml`, `pages.yml`, `release.yml`, `publish-stores.yml`, `gitleaks.yml`, `screenshots.yml`, `performance-profile.yml`.

## Rules
- **Release distribution rule (mandatory)**: every `v*` tag push MUST ship all surfaces and run the `Release` workflow's final `publish-stores` job (`python3 tools/publish_stores.py`), which fans the release out to **every** channel registered in [`site/stores.json`](site/stores.json) per [`docs/DISTRIBUTION.md`](docs/DISTRIBUTION.md). Zero-gate channels publish from the tag push itself (GitHub Releases, Pages AltStore/Obtainium feeds, dedicated auto-synced Homebrew tap `muhib-karim/homebrew-sitara`, dedicated Scoop bucket `muhib-karim/scoop-sitara` + release-attached `sitara-scoop.json`, Komi Store discovery); secret-gated channels (F-Droid MR, WinGet PR, AUR push, Chocolatey push, Snap via `.github/workflows/snap-publish.yml`) submit automatically the moment their repo secret exists. Unconfigured channels must be reported by secret name in the run summary — never dropped silently. Flathub forbids AI-automated submission PRs, so the pipeline only attaches a ready `app.sitara.music.flathub.yml` manifest for a human submission (with the Flathub checklist + Linux video); the official Homebrew cask requires Developer ID notarization and repository notability first (the in-repo tap is live); vendor consoles are reported as `manual`. A release is not complete until the `publish-stores` job is green; re-run it for any tag with the `Publish Stores` workflow (`workflow_dispatch`). Adding a store means updating `site/stores.json`, adding an adapter in `tools/publish_stores.py`, documenting it in `docs/DISTRIBUTION.md`, and keeping the site + README banners in sync.
- **Packaging parity gate**: before tagging, run `python3 tools/update_packaging.py --sync --version X --build-code N ...` then `python3 tools/update_packaging.py --validate`; validation enforces the store registry, distribution-rule wiring, and cross-manifest version parity.
- Follow [`DESIGN.md`](DESIGN.md) as canonical visual source of truth across all 8 surfaces; never bump `site/studio/` static assets without incrementing `CACHE_NAME` in `site/studio/sw.js`.
- Never execute heavy builds (`gradle`, `cargo`, `xcodebuild`, Playwright) on low-power local VMs when cloud CI/Colab is required; run clean verification in cloud runners.
- Run `gitleaks` / secret hygiene checks before pushing; never commit secrets, API tokens, or local machine paths.
- Never alter committed Room schemas (`core/data/schemas/*.json`) without an explicit Room version bump, migration, and exported schema JSON in the same commit.
- Never mark YouTube AAC/Opus streams as lossless; preserve GPL-3.0 licensing (`LICENSE`, `NOTICE`) and `TranslationsTest.kt` / `ThemeContractTest.kt` invariants.

## Memory & Continuity
- `docs/PROJECT_BRAIN.md` holds persistent project status & verification ledger (auto-loaded via `CLAUDE.md`). Update before concluding milestone work.
- Engineering release reports live in `docs/reports/` (latest: `docs/reports/REPORT_v800_PERF_LEAN.md`).
