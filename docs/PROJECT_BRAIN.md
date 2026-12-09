# Sitara — Project Brain & Session Handoff

> Single source of truth for continuing work on `muhib-karim/sitara` from any machine or agent session. Loaded automatically via `CLAUDE.md` and `AGENTS.md`.

## Current State (2026-12-09)

- **Active version**: **Sitara v3.0.0 APEX**
  - Android: `versionName = "3.0.0"`, `versionCode = 30` (`app/build.gradle.kts`)
  - Desktop: `packageVersion = "3.0.0"` (`desktop/build.gradle.kts`), `APP_VERSION = "3.0.0"` (`DesktopStore.kt`), bundled JVM/TLS modules (`jdk.crypto.ec`, `java.instrument`, `java.logging`, `java.naming`, `java.prefs`, `jdk.unsupported`)
  - Web Studio PWA: `CACHE_NAME = "sitara-studio-v4"` (`site/studio/sw.js`)
- **GitHub repository**: `https://github.com/muhib-karim/sitara` (private repo, default branch `main`, GPL-3.0)
- **Live URLs**:
  - Homepage: `https://muhib-karim.github.io/sitara/`
  - Web Studio PWA: `https://muhib-karim.github.io/sitara/studio/`
- **Latest code & release tag on `origin`**:
  - `v3.0.0` annotated tag points to `44fd534` (`docs(release): prepare Sitara v3.0.0 APEX changelog, README, and multi-platform showcase`)
  - Code commits for v3.0.0 APEX (`73e6127..44fd534`):
    - `bc5448f` — Core: 5-node Signal Path (`AudioSignalPath`, `AudioSignalPathBuilder`), 1-tap Pure Bypass (`SoundAudioProcessor`), Zero-Cloud `SonicDna`, `TtmlParser` (word/duet TTML), `SimpMusicLyricsProvider`, `BetterLyricsProvider`, streaming lyrics waterfall
    - `8802731` — Android: API 33+ AGSL `LiquidGlassShader` & smoothstep `ArtworkMesh`, `AudioPipelineSheet`, 10-foot `CinemaStage`, 4-style `LyricShare` (with full-bleed `Vinyl` bloom), `SonicDna` card in `StatsScreen`, dock scrim sealing, EN/BN parity, 200+ refreshed Roborazzi baselines
    - `cebcf07` — Desktop (`:desktop`): SkSL 4-node shader & Fresnel Liquid Glass (`DesktopShaders.kt`), `DesktopPosterExporter` (pure-Skia high-DPI PNGs), `DesktopScreenshotHarness` (5× 2x Retina renders), `DesktopApexTest`, `mpv` JSON-IPC + fallback audio bridge, `FlowRow` Sonic DNA card, opaque modal scrims
    - `0375209` — Web (`site/` & `site/studio/`): WebGL2 `#version 300 es` ambient mesh (`shader.js`), unified floating Liquid Glass dock, 5-node Signal Path + live Pure Bypass, Dual-Deck Equal-Power AutoMix, 4-style Poster & Taste DNA Studio (`poster.js`), isolated 10-foot Cinema Mode, leak-proof 3-state sequential per-word karaoke sweep (`is-sung` / `is-sweeping` / unreached), hidden `Transliterate` on English tracks
    - `44fd534` — Docs/showcase: `README.md`, `CHANGELOG.md`, flagship Android/Desktop/Web renders in `docs/screenshots/`

## Verification Ledger (v3.0.0 APEX)

All automated build, test, visual, and security gates passed before pushing `v3.0.0`:
- **Static & syntax**: `ktlint 1.8.0` clean across all Kotlin sources; `node --check` clean on `site/app.js`, `site/studio/shader.js`, `poster.js`, `studio.js`, `sw.js`.
- **Unit & UI tests**: All 10 Android/JVM module suites + `:desktop:test` + all **508** `:app:testDebugUnitTest` cases + 200+ Roborazzi visual baselines (`verifyRoborazziDebug`) pass.
- **Multi-platform binaries**: `app-debug.apk` and Linux Desktop Uber JAR (`:desktop:packageUberJarForCurrentOS`) built cleanly.
- **Visual QA (13 updated renders across Android, Desktop 2x Retina, Web Desktop & Mobile)**: **11 PASS · 2 minor non-blocking POLISH · 0 FAIL**.
  - Playwright Chromium WebGL2 audit: `0` console errors, `0` page errors, `0` 404s, `overflow=0px` (1440×900 & 390×844), strictly monotonic karaoke word sweep with `background-image: none` on all unreached words.
- **Security**: `gitleaks` scan clean (`0` leaks).
- Full engineering details and commit ledger live in [REPORT_v300.md](reports/REPORT_v300.md).

## Immediate Pending / Follow-Up Items

When resuming in a new session, start here:

1. **Unblock & verify GitHub Pages + `v3.0.0` GitHub Release workflows (TOP PRIORITY)**
   - As of `2026-12-09`, `https://muhib-karim.github.io/sitara/` is still serving the earlier `2026-12-07 12:09 GMT` v2.2 build (`/studio/shader.js` → `404`), and GitHub Releases still stops at `v1.0.0` (no `v3.0.0` release published yet).
   - Commit `73e6127` (`ci: PR-only builds to save Actions minutes (#5)`) indicates the private repo may have hit or restricted its GitHub Actions minutes/billing quota.
   - Action: Inspect `https://github.com/muhib-karim/sitara/actions/workflows/pages.yml` and `https://github.com/muhib-karim/sitara/actions/workflows/release.yml`, confirm Actions minutes/billing or runner errors, and manually dispatch `pages.yml` and re-run `release.yml` for tag `v3.0.0` (so signed `sitara-v3.0.0.apk`, `SHA256SUMS`, `.deb`, `.dmg`, `.msi`, and Desktop JARs attach to the `v3.0.0` GitHub Release).
2. **Real-hardware & residential-IP checks** (never tested on physical devices; cloud IPs are bot-checked by YouTube):
   - Live YouTube Music streams, fallback routes, and bot-check recovery on a residential network
   - Android Auto head unit, Glance widget on Pixel/Samsung launchers, Bluetooth/lock-screen controls, physical TalkBack walkthrough
   - Native Desktop installers (`.dmg` on macOS, `.msi` on Windows, `.deb` on Linux) + real `mpv` IPC playback
   - Native speaker review of Bangla (`values-bn`) strings
3. **Optional minor visual polish** (non-blocking):
   - Android `stats_dark.png`: `All time` chip fits text cleanly, right pill cap sits ~2px from viewport edge.
   - Desktop `desktop_poster_studio.png`: faint ~5–8% ghosting of Home cards outside inner modal cards.
   - Web Studio desktop `web_studio_desktop.png`: inline track-row heart/`+` icons over the brightest coral-rose shader lobe have softer contrast than the main stage Heart button.
4. **Optional GitHub repo housekeeping**:
   - Stale draft PR #1 (`SITARA100 passes 2 + 3`, already superseded by `v1.0.0`..`v3.0.0`)
   - Historical branches still on remote: `beta/pass2-review`, `ci/perf-gate-zero-frames`, `ci/pr-only-builds`, `docs/homepage`

## Design & Engineering Invariants (Do Not Regress)

- **Desktop dark glass**: Never call `chrome.activeGlassFill.copy(alpha = 0.5f+)` in dark mode — `activeGlassFill` is pure white (`0.13f` alpha), so replacing its alpha with `0.5f..0.92f` turns dark glass pills/tabs/footers into opaque white/gray slabs. Always use `chrome.cardSurface` / `chrome.cardElevated` or low-alpha tints (`0.07f..0.16f`).
- **Web karaoke sweep**: Never apply a single `linear-gradient` with `#ffffff 0%` to unreached `.karaoke-word` spans (CSS clamps negative stops up to `0%`, lighting leading characters of future words). Keep the 3-state class model: unreached (`background-image: none`), `.is-sung` (solid `#ffffff`), and `.is-sweeping` (`inline-block` + offset `--wf-a`/`--wf-b` stops, `no-repeat`).
- **Web Cinema Mode**: Hide `.studio-app` and `.dock-shell` via `body.is-cinema` while keeping the WebGL2 `#ambient-shader` canvas visible behind `.cinema-overlay`.
- **Android `AudioSignalPath`**: Lossy codecs (`OPUS`, `AAC`) report `SignalNodeStatus.PROCESSED` on the Source node (not `ENHANCED`), matching Desktop semantics.
- **No `BoxWithConstraints` subcomposition inside `WaveformScrubber`** (causes `performMeasureAndLayout` crash in Robolectric landscape); use `Box` + `onSizeChanged`.
- **No `IntrinsicSize.Min` wrapping `FlowRow`** inside `AudioPipelineSheet`; draw vertical rails via `drawBehind`.

## Session Log

- `2026-10-26`: `v1.0.0` released (`f3b69de`, Android APK).
- `2026-12-07`: Shipped v2.1 (`df2aefe..7614724`) and v2.2 (`7614724..010e783`) Liquid Glass multi-platform architecture across Android, Desktop, and Web Studio.
- `2026-12-07`: Built, verified (6 Colab GPU gates, 508 Android tests, Desktop Retina SkSL renders, Playwright WebGL2 audit, Visual QA 11 PASS / 2 POLISH / 0 FAIL, `gitleaks` 0 leaks), committed (`bc5448f..44fd534`), and tagged **Sitara v3.0.0 APEX** (`v3.0.0`). Stopped all Sitara Colab VMs.
- `2026-12-09`: Upgraded repo continuity & architecture docs (`AGENTS.md`, `PRODUCT.md`, `docs/PROJECT_BRAIN.md`, `docs/ARCHITECTURE.md`, `docs/plan/PARITY.md`, `docs/reports/REPORT_v300.md`) so future sessions can resume seamlessly from any machine.
