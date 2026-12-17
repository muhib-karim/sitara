# Sitara — Project Brain & Session Handoff

> Single source of truth for continuing work on `muhib-karim/sitara` from any machine or agent session. Loaded automatically via `CLAUDE.md` and `AGENTS.md`.

## Current State (2026-12-17)

- **Active version**: **Sitara v6.0.0** (Public open-source under GPL-3.0 across 7 surfaces: Android Phone/Tablet/Auto, Android TV Leanback, Desktop macOS/Windows/Linux, Desktop Big-Picture TV Mode, Homepage, WebGL2 Web Studio PWA, and Smart TV `site/tv/`)
  - Android & Android TV: `versionName = "6.0.0"`, `versionCode = 60` (`app/build.gradle.kts`), R8 release APK **`6.4 MiB`** (`6,679,497` B incl. `arm64-v8a`, `armeabi-v7a`, `x86_64` `libsitara_core.so`, `RELEASE_COVERS=0`; `app-debug.apk` `26,531,910` B)
  - Desktop & Big-Picture TV Mode: `packageVersion = "6.0.0"` (`desktop/build.gradle.kts`, `DesktopStore.APP_VERSION = "6.0.0"`), Linux Uber JAR **`42.6 MiB`** (`44,627,768` B incl. `linux-x86_64/libsitara_core.so`), Linux `.deb` **`58.6 MiB`** (`61,473,444` B)
  - Web Studio PWA & Smart TV Web: `CACHE_NAME = "sitara-studio-v10"` (`site/studio/sw.js`), `site/tv/` D-Pad & Gamepad TV Web App (with Bangla & Light/Dark switchers), Binaryen v122 `-O4` **`308,443 B`** SIMD128 WebAssembly (`site/studio/pkg/sitara_core_bg.wasm`), self-hosted `Inter` TTF webfonts (`site/assets/fonts/`), `10` deterministic `512x512` photography covers (`site/assets/covers/`), shared `site/glass.css` & `site/shared.js`
  - Rust Core (`rust/sitara-core`): `version = "6.0.0"` (`Cargo.toml` / `Cargo.lock`), Buy Me a Coffee funding metadata (`.github/FUNDING.yml` & `README.md`)
- **GitHub repository**: `https://github.com/muhib-karim/sitara` (**Public**, default branch `main`, GPL-3.0)
- **Live URLs**:
  - Homepage: `https://muhib-karim.github.io/sitara/`
  - Web Studio PWA: `https://muhib-karim.github.io/sitara/studio/`
  - Smart TV 10-Foot Web App: `https://muhib-karim.github.io/sitara/tv/`
- **Codebase Metrics (Measured at v6.0.0)**:
  - Core & Sources (`core/*/src/main` + `source/*/src/main`): `44` files, `7,589` lines
  - Android UI (`app/src/main` + `feature/*/src/main`, incl. `SitaraTvShell`): `17` files, `7,465` lines
  - Desktop (`desktop/src/main`, incl. `DesktopTvMode`): `13` files, `6,671` lines
  - Web (`site/` HTML/CSS/JS incl. `site/tv/`, excl. `site/studio/pkg/`): `15` files, `5,335` lines
  - **Strict `main` production (`.kt/.js/.css/.html`)**: `89` files, **`27,060`** lines · `+ 7,301` Rust lines (`10` files) · **`23,531`** Kotlin test lines (`169` files)

## Verification Ledger (2026-12-16 Post-Edit v6.0.0)

- **Node v22 WASM Parity & JS Syntax (`sitara-v6-desktop-web` & local)**: All `8` scripts pass `node --check`; `bench_parity.mjs` `PARITY_OK` in `wasm-node` and `SITARA_FORCE_JS=1`: **`5,693.85×`** 10k fuzzy (`4.41 µs`), **`2,513.12×`** 100k 3-gram (`4.17 µs` vs `8.06 µs` JS), **`9.73×`** 48×48 OKLCH (`69.24 µs` vs `673.93 µs` JS), **`2.05×`** 32×256-pt FFT+LUFS+Beat (`330.57 µs`), `2.00 µs` Bangla transliteration.
- **OpenJDK 21 Live JNI Probe (`sitara-v6-desktop-web`)**: Loaded `libsitara_core.so` (`JNI_BACKEND=Rust Native SIMD`), `100k` JNI search **`1.82 µs`** (**`490,165.4×`** vs `891,365.84 µs` JVM `FuzzySearch`), DSP + Spectrum (`spec_len=28`, `rms=0.16825014`), OKLCH palette, transliteration, Camelot/BPM (`8A / A minor / 176 BPM`).
- **Gradle Module & Desktop Tests**: **`946 / 946` PASS** across `16` non-desktop modules (`0` fail/err/skip) + **`23 / 23` PASS** `:desktop:test` (`0` fail/err/skip); `ktlint 1.8.0` clean (`0` errors across all Kotlin/Gradle files).
- **Android & TV App + Roborazzi (`sitara-v6-android`)**: **`515 / 515` PASS** (`:app:testDebugUnitTest` + `:app:verifyRoborazziDebug`) with **`204`** v6.0.0 Roborazzi PNG baselines and **`6,679,497 B`** (`6.4 MiB`) R8 Release APK (`RELEASE_COVERS=0`).
- **Desktop & Web Playwright Audit (`sitara-v6-desktop-web`)**: **`7 / 7`** `2880×1800` Desktop renders (incl. `desktop_tv_bigpicture`); staged `_site/` Playwright Chromium confirmed `WEB_AUDIT_GREEN` (`backend=wasm-web`, `gl_home=True`, `gl_studio=True`, `overflows=(0,0,0,0,0)`, `errors=0`, `fails=0`) across Homepage, Web Studio, and `site/tv/` D-Pad flows.
- **Independent Visual QA Loop**: **`32 / 32 PASS · 0 POLISH · 0 FAIL`** across all showcase and brand PNGs (`10/32 -> 15/32 -> 22/32 -> 27/32 -> 29/32 -> 32/32 PASS`).
- **Security & Hygiene**: Clean-source & full-history `gitleaks` (`0` leaks), unchanged Room schema baselines (`core/data/schemas/*.json`), verified `sha256sum -c SHA256SUMS` across all 5 release binary/archive files. Full details in [REPORT_v600.md](reports/REPORT_v600.md).
- **Cloud Autonomous End-User UX Testing (2026-12-17, `.github/workflows/end-user-agents.yml`, Run `50137987726`, `mode=full` vs live GitHub Pages)**: **`9/9` testable surfaces · `16/16` personas · `87/87` journeys passed · `0` blocking bugs · `0` agent confusion · `0` cross-surface gaps · `0` advisory findings**. (Documented cloud blockers: Android Auto lacks DHU runtime on GHA runners; no BYOK LLM keys configured.)
- **Cloud Recorded Performance & Baseline Profile (2026-12-17, `.github/workflows/performance-profile.yml`, Run `50142845153`)**: Re-recorded `app/src/main/baseline-prof.txt` (`3,571` lines) on API 34 (`1,532 ms` cold start vs `2,282 ms` ceiling; `150 ms` p90 Home vs `195 ms`; `150 ms` p90 Library vs `260 ms`; `startup=1/1`, `home=1/1`, `library=1/1` R8 release profile coverage).
- **Cloud Workflow & Source Fixes (2026-12-17)**: Updated `tools/capture-device-screens.py` lyrics readiness probe to `"Every window keeps a spark"` matching v6.0.0 `SampleCatalog.demoLyricsLrc`; added `FEmusic_charts` + playlist browse fallback in `YouTubeMusicSource.chart` / `YouTubeMappers.kt` replacing retired `trending_music` kiosk; made `.github/workflows/release.yml` upload `--clobber` idempotent when a release already exists.

## Known Infrastructure & Hardware Follow-Ups

1. **Real-Hardware & Residential-IP Checks**:
   - Physical phone USB DAC / Bluetooth LDAC routing, physical Android TV / Smart TV remote test, residential YouTube + SponsorBlock live latency, Android Auto head unit, Glance launcher widget, TalkBack walkthrough, native macOS `.dmg` / Windows `.msi` runtime tests, and native Bangla reviewer pass.

## Design & Engineering Invariants (Do Not Regress)

- **Carbon Studio & Archival Gallery Paper Tokens**: Dark `#08080A` / `#111114` (`rgba(255,255,255,0.08)` hairlines, flat `#F5F5F7` acoustic mark), Light `#F6F5F2` / `#FFFFFF` (`#874B00` high-contrast amber links), `dockTint = 0.98f` / `0.97f` over scrolled lists so text never bleeds behind floating mini-players.
- **Equalizer Fader Touch Length**: Keep vertical EQ `Fader` at `Modifier.height(140.dp)` (`>= 160dp` unrotated slider+thumb bounds asserted by `PlayerInteractionTest.everyBandIsNamedForScreenReaders`).
- **Android Adaptive Safe Zone**: Keep `ic_launcher_monochrome.xml` geometry within `[18..90]` bounds for `LauncherShortcutsTest`.
- **Desktop & Web Karaoke Guards**: Guard `styledLine` word end extension on `!full[ae - 1].isWhitespace()` so trailing token whitespace never highlights the next word; anchor Android `SyncedLyrics` top scroll at `active <= 3`; align Web EQ canvas band centers directly from visible `.eq-fader-col` DOM centers.
- **Binaryen version for `wasm-bindgen`**: Never optimize `site/studio/pkg/` or `pkg-node` with `wasm-opt` older than Binaryen v122.
- **No `BoxWithConstraints` inside `WaveformScrubber`**; no `IntrinsicSize.Min` wrapping `FlowRow` in `AudioPipelineSheet`.

## Session Log

- `2026-10-26`: `v1.0.0` released (`f3b69de`, Android APK).
- `2026-12-07`: `v3.0.0` APEX released across Android, Desktop, and Web Studio.
- `2026-12-15` – `2026-12-16`: `v4.0.0` NOVA & `v5.0.0` shipped Theme Engine, Rust SIMD128/JNI (`libsitara_core.so`), AutoEQ, SponsorBlock, Camelot DJ, and LAN Jam v2.
- `2026-12-16`: **Sitara v6.0.0** released — Carbon Studio & Archival Gallery Paper full visual overhaul across all 7 surfaces, 10 editorial `512x512` photographs, flat `#F5F5F7` acoustic mark, Android TV Leanback (`SitaraTvActivity` / `SitaraTvShell`), Desktop Big-Picture TV Mode (`DesktopTvMode`), Smart TV 10-foot Web App (`site/tv/`), adaptive Tablet shelf compaction, `1,484/1,484` Kotlin/Gradle tests (`204` Roborazzi baselines), `32/32 PASS` Visual QA, repository switched Public under GPL-3.0, GitHub Release `v6.0.0`, and live GitHub Pages (`site/`, `studio/`, `tv/`).
- `2026-12-17`: Added Cloud-Only Autonomous End-User UX Testing layer (`end-user-agents.yml`, PRs `#6`–`#9`), resolved all cross-surface Desktop/Web/Studio/Smart TV UX, Bangla i18n, a11y, and touch-target findings (`9/9` surfaces · `16/16` personas · `87/87` journeys passed on live GitHub Pages in run `50137987726`), refreshed v6.0.0 `baseline-prof.txt` (`50142845153`), fixed `Device screens` lyrics probe, `FEmusic_charts` trending chart fallback, idempotent `Release` workflow, `6.0.0` internal version alignment, and Buy Me a Coffee funding metadata.
