# Sitara — Project Brain & Session Handoff

> Single source of truth for continuing work on `muhib-karim/sitara` from any machine or agent session. Loaded automatically via `CLAUDE.md` and `AGENTS.md`.

## Current State (2026-12-16)

- **Active version**: **Sitara v4.0 NOVA (`-50.0%` strict LOC above `7c456cb` / `-76.2%` vs `v3.0.0`, live Rust SIMD128 WASM + Android/Desktop JNI)**
  - Android: `versionName = "3.0.0"`, `versionCode = 30` (`app/build.gradle.kts`), R8 release APK **`7.4 MiB`** (`7,760,673` B incl. `arm64-v8a`, `armeabi-v7a`, `x86_64` `libsitara_core.so`; `app-debug.apk` `26.3 MiB` / `27,533,763` B)
  - Desktop: `packageVersion = "3.0.0"` (`desktop/build.gradle.kts`), `APP_VERSION = "3.0.0"`, Linux Uber JAR **`42.2 MiB`** (`44,214,193` B incl. `linux-x86_64/libsitara_core.so`)
  - Web Studio PWA: `CACHE_NAME = "sitara-studio-v6"` (`site/studio/sw.js`), live compiled `294 KB` fat-LTO Rust SIMD128 WebAssembly (`site/studio/pkg/sitara_core_bg.wasm`), shared `site/glass.css` & `site/shared.js`
- **GitHub repository**: `https://github.com/muhib-karim/sitara` (private repo, default branch `main`, GPL-3.0)
- **Live URLs**:
  - Homepage: `https://muhib-karim.github.io/sitara/`
  - Web Studio PWA: `https://muhib-karim.github.io/sitara/studio/`
- **Production Codebase Footprint (v4.0 NOVA vs `7c456cb` & `cb9d9de` `v3.0.0`)**:
  - Core & Sources (`core/*/src/main` + `source/*/src/main`): `20,080 → 12,397 → 6,104` lines (`-50.8%` vs `7c456cb`, `42` files)
  - Android UI (`app/src/main` + `feature/*/src/main`): `14,465 → 8,381 → 4,445` lines (`-47.0%` vs `7c456cb`, `16` files)
  - Desktop (`desktop/src/main`): `14,929 → 4,864 → 2,388` lines (`-50.9%` vs `7c456cb`, `10` files)
  - Web (`site/`, excl. `site/studio/pkg/`): `14,493 → 4,464 → 2,117` lines (`-52.6%` vs `7c456cb`, `12` files)
  - **Strict `main`-only prod (`.kt/.js/.css/.html`, excl. `pkg/`)**: **`30,106 → 15,054` lines (`-50.00%`, `-15,052` lines; `-76.18%` vs `v3.0.0` `63,212` lines)** · `15,732` incl. debug/benchmark harnesses · `5,554` Rust lines · `22,559` Kotlin test lines (`0` deleted)

## Verification Ledger (2026-12-16 Post-Edit v4.0 NOVA)

All 8 automated build, test, JNI/WASM, visual, and security gates ran **after the final code edit** on ephemeral cloud VMs (both stopped cleanly afterward):
- **Gates 1–2 (Rust + SIMD128 WASM + Parity)**: `11/11` `cargo test --release` (`0.09s`) and `11/11` `--features wasm` (`0.09s`); `bench_parity.mjs` `PARITY_OK` in `wasm-node` and `SITARA_FORCE_JS=1` (**`5,275.1×`** 10k fuzzy `4.95 µs`, **`3,495.0×`** 100k 3-gram `3.05 µs`, **`17.1×`** OKLCH palette `44.84 µs`, **`2.12×`** FFT+LUFS+Beat `325.78 µs`, `2.36 µs` Bangla transliteration).
- **Gate 3 (Lint & JS Syntax)**: `ktlint 1.8.0` clean across all `src/**/*.kt` (`0` errors); `node --check` clean on all Web JS bundles.
- **Gate 4 (17 Module + Desktop Suites & Live JNI)**: **`939 / 939` PASS** across all 17 Gradle module & `:desktop:test` suites (`0` fail/err/skip); live OpenJDK 21 `JniProbe` confirmed `libsitara_core.so` (`isNativeActive=true`, `Rust Native SIMD`) across all 5 native calls.
- **Gate 5 (Android App + Roborazzi)**: Recorded **`201`** fresh v4.0 NOVA baselines; **`508 / 508` PASS** (`:app:testDebugUnitTest` + `:app:verifyRoborazziDebug`).
- **Gate 6 (Multi-Platform Builds)**: `app-debug.apk` (`27,533,763` B / `26.3 MiB`), R8 `app-release-unsigned.apk` (`7,760,673` B / `7.4 MiB`), `Sitara-linux-x64-3.0.0.jar` (`44,214,193` B / `42.2 MiB`).
- **Gate 7 (Desktop 2× Retina + Playwright WebGL2/WASM Audit)**: 5/5 `2880×1800` Desktop SkSL renders + 9/9 2× Retina Playwright captures on staged `_site/` verifying `SitaraCore.getBackend() === "wasm-web"`, active WebGL2/WebGL contexts, `0px` overflow at `1440×900` & `390×844`, strictly monotonic 3-state karaoke sweep, `body.is-cinema`, `0` console/page/local-HTTP errors.
- **Visual QA (Independent Audit + Post-Polish Check)**: Resolved all 7 reported polish items (borderless `InlineLyricStrip` below `PlayerControls`, gapless Desktop Signal Path photon spine, Web navbar `Light` toggle alignment, horizontal drawer action buttons, centered Web Signal Path beam, smoothed Poster Studio bottom mask, DNA EQ spacing); post-polish Visual QA confirmed **`10 / 10 PASS · 0 POLISH · 0 FAIL`**.
- **Gate 8 (Security & Hygiene)**: `gitleaks` scanned `384.49 MB` cleanly (`0` leaks). Full details in [REPORT_v400.md](reports/REPORT_v400.md).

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
- `2026-12-16`: Shipped **Sitara v4.0 NOVA** — Theme Engine 4.0 (Obsidian Dark `#090A0D`, Warm Alabaster `#FAF9F7`, Luminous Starlight Gold `#F5B841`/`#9A5600`, 3 Material Modes, clamped OKLCH meshes), **Sitara Sing**, **Bauer Crossfeed**, **Harmonic Camelot DJ** (`1A–12B`), **A–B Practice Loop**, `294 KB` SIMD128 WASM + native Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`) & Linux x64 JNI `libsitara_core.so`, and another **`-50.0%`** strict LOC reduction (`30,106 → 15,054` `main` lines; `-76.2%` vs `v3.0.0`, `22,559` test lines preserved). Re-verified all 8 gates post-edit (`ktlint`, `939/939` module/Desktop tests, live JNI `5/5`, `508/508` Android + `201` Roborazzi baselines, `7.4 MiB` R8 APK / `42.2 MiB` JAR, `5/5` Desktop Retina, `9/9` Web Retina `wasm-web`, `10/10 PASS` Post-Polish Visual QA, `gitleaks` 0 leaks), refreshed `docs/screenshots/`, and stopped all Colab VMs.
