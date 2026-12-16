# AGENTS.md — project rules for coding agents (Antigravity, Claude Code, Codex, others)

## Project
- What it is: **Sitara v6.0.0**, a public open-source (`GPL-3.0`), seven-surface music studio across **Android Phone/Tablet/Auto**, **Android TV Leanback** (`SitaraTvActivity`), **Desktop (macOS, Windows, Linux)** + **Big-Picture TV Mode** (`DesktopTvMode`), **Homepage** (`site/`), **WebGL2 Web Studio PWA** (`site/studio/`), and **Smart TV 10-Foot Web App** (`site/tv/`), pairing Carbon Studio & Archival Gallery Paper design with a fat-LTO Rust SIMD128 & JNI core (`rust/sitara-core`).
- Stack:
  - **Android & Android TV**: Kotlin 2.4, Jetpack Compose, Material 3, Media3 1.10, Room, DataStore, Haze + API 33+ AGSL shaders (`gradle/libs.versions.toml`, Gradle 9.8.1, JDK 21, Android SDK 37, `versionCode = 60`, `versionName = "6.0.0"`), plus `SitaraTvShell` Leanback D-Pad interface and `tv_banner.xml`.
  - **Desktop (`:desktop`)**: Compose Multiplatform Desktop (`packageVersion = "6.0.0"`, Skiko GPU + SkSL shaders, pure-Skia poster exporter, `DesktopTvMode` living-room TV mode), `mpv` JSON-IPC (Unix socket + Windows named pipe) with `ffplay`/`vlc` fallback, Discord Rich Presence (`DesktopDiscordRpc`), `DesktopSponsorBlock`, JVM 17 target.
  - **Web (`site/`, `site/studio/`, `site/tv/`)**: Carbon Studio Homepage (`site/app.js`, `site/styles.css`), installable WebGL2 (`#version 300 es`) & Web Audio Studio PWA (`sitara-studio-v9`, zero build step) + `site/tv/` 10-foot D-Pad & Gamepad TV Web App (`tv.css`, `tv.js`), self-hosted `Inter` TTF fonts + `308,443 B` Binaryen v122 `-O4` SIMD128 WASM (`site/studio/pkg/`).
  - **Native Core (`rust/sitara-core`)**: Fat-LTO Rust crate compiling to Android JNI (`arm64-v8a`, `armeabi-v7a`, `x86_64`), Desktop JNI (`Linux x86_64`, `Windows x86_64`, `macOS`), C-ABI (`include/sitara_core.h`), and SIMD128 WASM (`wasm-pkg-web` + `wasm-pkg-node`).
- Entry points:
  - `app/` (`SitaraActivity`, `SitaraTvActivity`, `core/*`, `feature/*`, `source/*`), `desktop/` (`SitaraDesktopMain`, `DesktopUi`, `DesktopStage`, `DesktopTvMode`, `DesktopScreenshotHarness` rendering `7` HiDPI PNGs), and `site/` (`index.html`, `studio/`, `tv/`).

## Commands
- Android & TV build / tests (CI `.github/workflows/ci.yml` or cloud runner — JDK 21 `-XX:-UseContainerSupport` under container/gVisor, Gradle 9.8.1, Android SDK 37):
  - `ktlint` (v1.8.0): `ktlint --relative "app/src/**/*.kt" "core/*/src/**/*.kt" "desktop/src/**/*.kt" "feature/*/src/**/*.kt" "source/*/src/**/*.kt" "*.kts" "*/*.kts" "*/*/*.kts"`
  - `gradle test --continue` and `gradle :app:testDebugUnitTest`
  - `gradle :app:verifyRoborazziDebug` (`204` screenshot baselines in `app/src/test/screenshots/`; refresh via `:app:recordRoborazziDebug` or `.github/workflows/screenshots.yml`)
  - `gradle :app:assembleDebug` / `gradle :app:assembleRelease`
- Desktop build, tests & headless renders:
  - `gradle :desktop:test`
  - `gradle :desktop:run`
  - `gradle :desktop:renderDesktopScreenshots -PscreenshotDir=<dir>` (renders `7` deterministic HiDPI PNGs incl. `desktop_tv_bigpicture.png`)
  - `gradle :desktop:packageUberJarForCurrentOS` / `gradle :desktop:packageDeb` / `packageDmg` / `packageMsi`
- Rust & Web checks:
  - `cargo test --manifest-path rust/sitara-core/Cargo.toml --release` & `--features wasm`
  - `node --check` on all 8 JS files (`site/shared.js`, `site/app.js`, `site/tv/tv.js`, `site/studio/{sitara-core-bridge,shader,poster,studio,sw}.js`)
  - `node rust/sitara-core/bench/bench_parity.mjs` (both default `wasm-node` and `SITARA_FORCE_JS=1`)
  - Playwright Chromium verification over assembled `_site/` (mirroring `.github/workflows/pages.yml`: `site/` + `docs/assets/` + `docs/screenshots/`)
- Workflows:
  - `ci.yml`, `device-screens.yml`, `gitleaks.yml`: `pull_request` / `workflow_dispatch`
  - `pages.yml` (and `gh-pages` branch mirror when Actions quota/billing is constrained): publishes `site/` (including `studio/` and `tv/`), `docs/assets/`, and `docs/screenshots/`
  - `release.yml`: tag `vX.Y.Z` verifies Rust, builds Android APK + WASM + `SHA256SUMS` + OS Desktop JNI/installers and publishes the GitHub Release.

## Rules
- Tests first; verify every modified layer before committing or tagging. Never force-push or move published tags.
- Run `gitleaks` against clean source before pushing code changes. No secrets, tokens, or local machine paths in the repo.
- Never alter committed Room schemas (`core/data/schemas/*.json`) without an explicit Room version bump, migration, and exported schema JSON in the same commit.
- Visual bar: Carbon Studio (`#08080A` / `#111114`) & Archival Gallery Paper (`#F6F5F2` / `#FFFFFF`) with flat `#F5F5F7` acoustic mark, Starlight Gold `#F5B841` focus highlights — no underlying text bleed behind floating mini-players, WCAG AA contrast (`>= 4.5:1`), guarded per-word karaoke sweep, zero orphan poster lines, and TV overscan safety (`>= 48px` bottom clearance).
- Original code, artwork, photography covers, shaders, and logo only. Never label YouTube audio as lossless.
- Licence: GPL-3.0 (see `LICENSE` and `NOTICE`).

## Memory & Continuity
- `docs/PROJECT_BRAIN.md` is this repo's persistent memory and handoff state (auto-loaded by `CLAUDE.md`). Read it first in every new session and update Status / Session log before stopping.
- Engineering release reports live in `docs/reports/` (latest: `docs/reports/REPORT_v600.md`).
- Decisions that should outlive this repo also go to the `memory` MCP tool, named `sitara`.
