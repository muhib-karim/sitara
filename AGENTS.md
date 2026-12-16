# AGENTS.md — project rules for coding agents (Antigravity, Claude Code, Codex, others)

## Project
- What it is: **Sitara v5.0.0**, an independent, open-source, multi-platform music studio across **Android**, **Desktop (macOS, Windows, Linux)**, and **Web Studio PWA**, pairing optical Liquid Glass craft with a fat-LTO Rust SIMD128 & JNI core (`rust/sitara-core`).
- Stack:
  - **Android**: Kotlin 2.4, Jetpack Compose, Material 3, Media3 1.10, Room, DataStore, Haze + API 33+ AGSL shaders (`gradle/libs.versions.toml`, Gradle 9.8.1, JDK 21, Android SDK 37, `versionCode = 50`, `versionName = "5.0.0"`).
  - **Desktop (`:desktop`)**: Compose Multiplatform Desktop (`packageVersion = "5.0.0"`, Skiko GPU + SkSL shaders, pure-Skia poster exporter), `mpv` JSON-IPC (Unix socket + Windows named pipe) with `ffplay`/`vlc` fallback, Discord Rich Presence (`DesktopDiscordRpc`), `DesktopSponsorBlock`, JVM 17 target.
  - **Web (`site/` & `site/studio/`)**: Static Homepage + installable WebGL2 (`#version 300 es`) & Web Audio API Studio PWA (`sitara-studio-v8`, zero build step) + self-hosted `Inter` TTF fonts + `308,443 B` Binaryen v122 `-O4` SIMD128 WASM (`site/studio/pkg/`).
  - **Native Core (`rust/sitara-core` v5.0.0)**: Rust crate compiling to Android JNI (`arm64-v8a`, `armeabi-v7a`, `x86_64`), Desktop JNI (`Linux x86_64`, `Windows x86_64`, `macOS`), C-ABI (`include/sitara_core.h`), and SIMD128 WASM (`wasm-pkg-web` + `wasm-pkg-node`).
- Entry points:
  - `app/` (`app.sitara.music`), `core/*` (`model`, `common`, `data`, `player`, `designsystem`), `feature/*` (`home`, `search`, `library`, `player`, `settings`), `source/*` (`api`, `youtube`, `lyrics`, `scrobble`, `spotify`, `fake`).
  - `desktop/` (native 3-pane Liquid Glass workstation + headless 2x Retina screenshot harness rendering 6 PNGs incl. `desktop_equalizer.png`).
  - `site/` (Homepage) and `site/studio/` (Web Studio PWA + `sitara-core-bridge.js`, `shader.js`, `poster.js`, `studio.js`, `sw.js`).

## Commands
- Android build & tests (CI `.github/workflows/ci.yml` or cloud runner — JDK 21 `-XX:-UseContainerSupport` under container/gVisor, Gradle 9.8.1, Android SDK 37):
  - `ktlint` (v1.8.0): `ktlint --relative "app/src/**/*.kt" "core/*/src/**/*.kt" "desktop/src/**/*.kt" "feature/*/src/**/*.kt" "source/*/src/**/*.kt" "*.kts" "*/*.kts" "*/*/*.kts"`
  - `gradle test --continue` and `gradle :app:testDebugUnitTest`
  - `gradle :app:verifyRoborazziDebug` (201 screenshot baselines in `app/src/test/screenshots/`; refresh via `:app:recordRoborazziDebug` or `.github/workflows/screenshots.yml`)
  - `gradle :app:assembleDebug` / `gradle :app:assembleRelease`
- Desktop build, tests & headless renders:
  - `gradle :desktop:test`
  - `gradle :desktop:run`
  - `gradle :desktop:renderDesktopScreenshots -PscreenshotDir=<dir>` (renders 6 deterministic 2x Retina SkSL PNGs)
  - `gradle :desktop:packageUberJarForCurrentOS` / `gradle :desktop:packageDeb` / `packageDmg` / `packageMsi`
- Rust & Web checks:
  - `cargo test --manifest-path rust/sitara-core/Cargo.toml --release` (`14` tests) & `--features wasm` (`15` tests)
  - `node --check site/shared.js site/app.js site/studio/sitara-core-bridge.js site/studio/shader.js site/studio/poster.js site/studio/studio.js site/studio/sw.js`
  - `node rust/sitara-core/bench/bench_parity.mjs` (both default `wasm-node` and `SITARA_FORCE_JS=1`)
  - Playwright Chromium verification over assembled `_site/` (mirroring `.github/workflows/pages.yml`: `site/` + `docs/assets/` + `docs/screenshots/`)
- Workflows:
  - `ci.yml`, `device-screens.yml`, `gitleaks.yml`: `pull_request` / `workflow_dispatch` (or `push` for gitleaks)
  - `pages.yml`: deploys `site/` + `docs/assets/` + `docs/screenshots/` on `push` to `main` or `workflow_dispatch`
  - `release.yml`: tag `vX.Y.Z` verifies Rust, builds Android APK + WASM + `SHA256SUMS` + OS Desktop JNI/installers and publishes the GitHub Release.

## Rules
- Tests first; verify every modified layer before committing or tagging. Never force-push or move published tags.
- Run `gitleaks` against clean source before pushing code changes. No secrets, tokens, or local machine paths in the repo.
- Never alter committed Room schemas (`core/data/schemas/*.json`) without an explicit Room version bump, migration, and exported schema JSON in the same commit.
- Visual bar: Optical Liquid Glass + Starlight Gold (`#F5B841` / `#874B00` light) — no opaque white/taupe slabs in dark mode, no text bleed behind floating mini-players, WCAG AA contrast (`>= 4.5:1`) on inactive lyrics and light accents, sequential per-word karaoke sweep without gradient leakage.
- Original code, artwork, shaders, and logo only. Never label YouTube audio as lossless.
- Licence: GPL-3.0 (see `LICENSE` and `NOTICE`).

## Memory & Continuity
- `docs/PROJECT_BRAIN.md` is this repo's persistent memory and handoff state (auto-loaded by `CLAUDE.md`). Read it first in every new session and update Status / Session log before stopping.
- Engineering release reports live in `docs/reports/` (latest: `docs/reports/REPORT_v500.md`).
- Decisions that should outlive this repo also go to the `memory` MCP tool, named `sitara`.
