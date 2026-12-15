# Sitara — Project Brain & Session Handoff

> Single source of truth for continuing work on `muhib-karim/sitara` from any machine or agent session. Loaded automatically via `CLAUDE.md` and `AGENTS.md`.

## Current State (2026-12-15)

- **Active version**: **Sitara v3.0.0 APEX + Extreme Optimization Pass (`-52.9%` prod LOC, live Rust WASM)**
  - Android: `versionName = "3.0.0"`, `versionCode = 30` (`app/build.gradle.kts`), minified R8 release APK **`6.3 MB`** (`app-debug.apk` `25 MB`)
  - Desktop: `packageVersion = "3.0.0"` (`desktop/build.gradle.kts`), `APP_VERSION = "3.0.0"` (`DesktopStore.kt`), Linux Uber JAR **`42 MB`**, bundled JVM/TLS modules (`jdk.crypto.ec`, `java.instrument`, `java.logging`, `java.naming`, `java.prefs`, `jdk.unsupported`)
  - Web Studio PWA: `CACHE_NAME = "sitara-studio-v5"` (`site/studio/sw.js`), live compiled `194 KB` fat-LTO Rust WebAssembly (`site/studio/pkg/sitara_core_bg.wasm`), shared `site/glass.css` & `site/shared.js`
- **GitHub repository**: `https://github.com/muhib-karim/sitara` (private repo, default branch `main`, GPL-3.0)
- **Live URLs**:
  - Homepage: `https://muhib-karim.github.io/sitara/`
  - Web Studio PWA: `https://muhib-karim.github.io/sitara/studio/`
- **Production Codebase Footprint (2026-12-15 extreme optimization pass above `8035c58`)**:
  - Core & Sources: `20,080 → 12,397` lines (`-38.3%`, `146` files)
  - Android UI (`:app` + `:feature:*`): `14,465 → 8,381` lines (`-42.1%`, `58 → 18` files)
  - Desktop (`:desktop`): `14,929 → 4,864` lines (`-67.4%`, `10` files)
  - Web (`site/`, excl. `pkg/`): `14,493 → 4,464` lines (`-69.2%`, `10 → 12` files)
  - **Total production `.kt/.js/.css/.html`**: **`63,967 → 30,106` lines (`-52.9%`, `-33,861` lines; `-51.0%` incl. `.xml/.kts`)** · `+ 1,908` Rust lines · `22,104` Kotlin test lines 100% preserved · `0` features removed
  - Pruned 34 obsolete internal AI scratchpads/plans; upgraded `README.md` to flagship production homepage.
- **Release tag on `origin`**: `v3.0.0` annotated tag at `44fd534` (unchanged; never force-moved).

## Verification Ledger (2026-12-15 Post-Optimization)

All 7 automated build, test, WASM, visual, and security gates passed on an ephemeral cloud runner (subsequently terminated):
- **Gate 1 (Lint)**: `ktlint 1.8.0` clean across all Kotlin sources (`app`, `core/*`, `feature/*`, `source/*`, `desktop`).
- **Gate 2 (Rust + WASM + JS)**: `cargo test --release` (7/7), `wasm-pack` Node & Web builds, `bench_parity.mjs` (`wasm-node` 100% parity: **`1,785.8×`** 10k fuzzy search vs JS / **`65.7×`** vs legacy, **`2.50×`** FFT+LUFS DSP) + `SITARA_FORCE_JS=1` 100% parity + `node --check` on all 8 Web JS files.
- **Gate 3 (Module & Desktop tests)**: All 17 Gradle module & `:desktop:test` suites passed.
- **Gate 4 (Android App + Roborazzi)**: All **508** `:app:testDebugUnitTest` + 200+ Roborazzi baselines (`verifyRoborazziDebug`) passed, including refreshed `stats*.png` baselines for the `All time` chip fix.
- **Gate 5 (Multi-platform builds)**: `app-debug.apk` (`25 MB`), R8 `app-release-unsigned.apk` (`6.3 MB`), and `Sitara-linux-x64-3.0.0.jar` (`42 MB`) assembled cleanly.
- **Gate 6 (Multi-platform renders + Live WASM Chromium audit)**: 5× `2880×1800` Desktop SkSL renders + 8× 2× Retina Playwright Chromium WebGL2 renders: `backend === "wasm-web"` (`wasmActive: true`, live LRC/binary-search/24-band FFT verified in browser), `0` console errors, `0` page errors, `0` 404s, `overflow=0px` (1440×900 & 390×844), strictly monotonic karaoke sweeps.
- **Visual QA (14 refreshed multi-platform renders)**: **14 PASS · 0 POLISH · 0 FAIL** (all previous polish items resolved: `All time` chip 91px right clearance, frame-1 Desktop `Lyrics` lens pill, zero Signal Path / Poster Studio modal ghosting, crisp white/crimson active inline Heart + darkened active track row in Web Studio).
- **Gate 7 (Security & Hygiene)**: `gitleaks` clean (`0` leaks); 24 live Markdown files with `0` broken relative links and `0` local path leaks.
- Full engineering details live in [REPORT_v300.md](reports/REPORT_v300.md).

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
3. **Optional GitHub repo housekeeping**:
   - Stale draft PR #1 (`SITARA100 passes 2 + 3`, already superseded by `v1.0.0`..`v3.0.0`)
   - Historical branches still on remote: `beta/pass2-review`, `ci/perf-gate-zero-frames`, `ci/pr-only-builds`, `docs/homepage`
   - Optional `v3.1.0` tag once private-repo Actions minutes are unblocked so Releases & GitHub Pages publish the `-52.9%` + live Rust WASM build.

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
- `2026-12-15`: Completed extreme multi-platform optimization (`-52.9%` prod LOC: `63,967 → 30,106` lines, zero features/tests cut), compiled & integrated live `194 KB` fat-LTO Rust WebAssembly (`site/studio/pkg/sitara_core_bg.wasm`), pruned 34 obsolete internal scratchpads, upgraded `README.md`, verified all 7 cloud gates (`ktlint`, Rust/WASM parity, 17 module suites, 508 Android + Roborazzi tests, `6.3 MB` R8 release APK + `42 MB` Desktop JAR, Desktop 2× Retina renders, live Chromium `wasm-web` Playwright audit, `gitleaks`), resolved all 4 visual polish items (**14/14 PASS · 0 POLISH · 0 FAIL**), and shut down the Colab VM.
