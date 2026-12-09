# AGENTS.md — project rules for coding agents (Antigravity, Claude Code, Codex, others)

## Project
- What it is: **Sitara v3.0.0 APEX**, an independent, open-source, multi-platform music player across **Android**, **Desktop (macOS, Windows, Linux)**, and **Web Studio PWA**, built around Apple Music Liquid Glass / Star & Orbit craft.
- Stack:
  - **Android**: Kotlin 2.4, Jetpack Compose, Material 3, Media3 1.10, Room, DataStore, Haze + API 33+ AGSL shaders (`gradle/libs.versions.toml`, Gradle 9.8.1, JDK 21, Android SDK 37).
  - **Desktop (`:desktop`)**: Compose Multiplatform Desktop (Skiko GPU + SkSL shaders, pure-Skia poster exporter), `mpv` JSON-IPC with `ffplay`/`vlc` fallback, JVM 17 target.
  - **Web (`site/` & `site/studio/`)**: Static GitHub Pages Homepage + installable WebGL2 (`#version 300 es`) & Web Audio API Studio PWA (zero build step).
- Entry points:
  - `app/` (`app.sitara.music`), `core/*` (`model`, `common`, `data`, `player`, `designsystem`), `feature/*` (`home`, `search`, `library`, `player`, `settings`), `source/*` (`api`, `youtube`, `lyrics`, `scrobble`, `spotify`, `fake`).
  - `desktop/` (native 3-pane Liquid Glass desktop app + headless 2x Retina screenshot harness).
  - `site/` (Homepage) and `site/studio/` (Web Studio PWA + `shader.js`, `poster.js`, `sw.js`).

## Commands
- Android build & tests (CI `.github/workflows/ci.yml` or cloud/GPU runner — requires JDK 21, Gradle 9.8.1, Android SDK 37):
  - `ktlint` (v1.8.0) across all Kotlin sources.
  - `gradle test --continue` and `gradle :app:testDebugUnitTest`.
  - `gradle :app:verifyRoborazziDebug` (screenshot baselines in `app/src/test/screenshots/`; refresh via `recordRoborazziDebug` or `.github/workflows/screenshots.yml`).
  - `gradle :app:assembleDebug` / `gradle :app:assembleRelease`.
- Desktop build, tests & headless renders:
  - `gradle :desktop:test`
  - `gradle :desktop:run`
  - `gradle :desktop:renderDesktopScreenshots -PscreenshotDir=<dir>` (renders 5 deterministic 2x Retina SkSL PNGs)
  - `gradle :desktop:packageUberJarForCurrentOS` / `gradle :desktop:packageDistributionForCurrentOS` (`.dmg`, `.msi`, `.deb`)
- Web checks:
  - `node --check site/app.js site/studio/shader.js site/studio/poster.js site/studio/studio.js site/studio/sw.js`
  - Playwright Chromium verification over assembled `_site/` (mirroring `.github/workflows/pages.yml`: `site/` + `docs/assets/` + `docs/screenshots/`).
- Workflows:
  - `ci.yml`, `device-screens.yml`, `gitleaks.yml`: run on `pull_request` and `workflow_dispatch` (changed in `73e6127` to conserve private-repo Actions minutes).
  - `pages.yml`: deploys `site/` + `docs/assets/` + `docs/screenshots/` on `push` to `main` or `workflow_dispatch`.
  - `release.yml`: tag `vX.Y.Z` builds signed Android release APK + `SHA256SUMS` + native Linux `.deb`, macOS `.dmg`, Windows `.msi` and Desktop Uber JARs and publishes the GitHub Release.

## Rules
- Tests first; verify every modified layer before committing or tagging. Never force-push or move published tags.
- Run a secret scan (`gitleaks`) before pushing code changes. No secrets, tokens, or local machine paths in the repo.
- Keep changes small, cohesive, and committed per logical track.
- Visual bar: Apple Music iOS 26 Liquid Glass & BitChord optical craft — no opaque gray/white slabs in dark mode, no wireframe gridlines, no raw pink-on-pink low-contrast foregrounds over dynamic artwork shaders, and verify sequential per-word karaoke sweep without gradient leakage.
- Original code, artwork, shaders, and logo only. Other apps are studied for craft and ideas, never copied.
- Licence: GPL-3.0 (see `LICENSE` and `NOTICE`).

## Memory & Continuity
- `docs/PROJECT_BRAIN.md` is this repo's persistent memory and handoff state (auto-loaded by `CLAUDE.md`). Read it first in every new session, update Status / Next steps after each meaningful milestone, and append a Session log entry before stopping.
- Engineering release reports live in `docs/reports/` (latest: `docs/reports/REPORT_v300.md`).
- Decisions that should outlive this repo also go to the `memory` MCP tool, named `sitara`.
