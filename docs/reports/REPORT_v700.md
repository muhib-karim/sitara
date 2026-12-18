# v7.0.0 Release Report: Eight-Platform Native iOS, Fast Anything Speedups, Ponytail Minimalism & Carbon Studio Design System

Date: 2026-12-18. Baseline: `v6.0.0` (`64a0f52`). Release train: **Sitara v7.0.0** across **Native iOS & iPadOS** (`ios/`, `MARKETING_VERSION = 7.0.0`, `CURRENT_PROJECT_VERSION = 70`), **Android Phone · Tablet · Auto** (`:app`, `versionCode = 70`, `versionName = "7.0.0"`), **Android TV Leanback** (`SitaraTvShell`), **Desktop** (macOS, Windows, Linux `:desktop` `packageVersion = "7.0.0"`), **Desktop Big-Picture TV Mode** (`DesktopTvMode`), **Homepage & WebGL2 Web Studio PWA** (`site/`, `site/studio/`, `sitara-studio-v11`), and **Smart TV 10-Foot Web App** (`site/tv/`).

## Summary Outcomes

1. **Native iOS & iPadOS Flagship (`ios/`, PR #13)**:
   - Expanded `rust/sitara-core` with thread-safe C-ABI (`SitaraStudioDspHandle`, `SitaraDspAnalyzerHandle`, `SitaraLibraryIndexHandle`, `sitara_parse_lyrics_json`, `sitara_free_cstring`) and universal device+simulator `SitaraCore.xcframework` (`module SitaraCoreFFI` via `ios/scripts/build-rust-xcframework.sh`).
   - Built native SwiftUI + Metal `AtmosphereShader` + hybrid `AVAudioEngine` / `AVPlayer` flagship app (`app.sitara.music`, `ios/` XcodeGen project, 10-band EQ, AutoEQ, Bauer Crossfeed, Sitara Sing, SponsorBlock, 6-script offline lyrics transliteration, 4-style `ImageRenderer` Poster Studio, Taste DNA, Backup v2 JSON, EN/BN localization, and `site/altstore.json`).
   - Added `macos-15` CI build/test/`.ipa` packaging (`ci.yml`), autonomous iPhone/iPad simulator UX agents (`tests/ux-agents/ios-agent.mjs`, `SitaraUxAgentUITests.swift`), and iOS release asset publication (`release.yml`).

2. **Canonical Design System (`DESIGN.md`) & Visual Brand Kit (`docs/assets/brand/`)**:
   - Consolidated every surface under Carbon Studio dark (`#0E0F12` canvas, `#131417` rail, `#181A1F` surface, `#2B2E36` hairline, Starlight Gold `#F6CA70`/`#F5B841`, Pure Emerald `#22C58B`) and Archival Gallery Paper light (`#FBF9F5`, `#F3F1EC`, `#FFFFFF`, `#A86416`, `#15803D`), tactile `0.97` press states, reduced-motion/visibility idle loop discipline, and sentence-case UI copy.
   - Added adaptive dark/light SVG + HiDPI PNG README banners (`banner-dark`, `banner-light`, `banner`), 8-surface architecture poster (`poster.svg`/`png`), and cloud telemetry chart (`benchmarks.svg`/`png`).

3. **Ponytail Code Discipline (`−37.5%` Audited LOC Reduction)**:

| Audited Surface Layer | Before | After Wave 2 | Reduction |
| --- | ---: | ---: | ---: |
| **Native iOS & iPadOS** (`19` Swift files in `ios/Sitara/`) | `10,567` | `5,407` | **`−48.8%`** |
| **Desktop, Android TV & `:feature:player`** (`18` Kotlin files) | `11,334` | `7,756` | **`−31.6%`** |
| **Web Studio & Smart TV JS** (`4` core JS modules) | `2,123` | `1,344` | **`−36.7%`** |
| **Rust Acceleration Core** (`8` `src/*.rs` modules) | `6,355` | `4,480` | **`−29.5%`** |
| **Total Audited Modules** | **`30,379`** | **`18,987`** | **`−37.5%`** |

## Verified Colab Fast Anything Benchmarks & Builds (`sitara-fast-anything`)

Measured on Colab x86_64 (`Intel Xeon @ 2.20 GHz`, Binaryen v134 `wasm-opt -O4 --enable-simd`, `fast-anything v1.8.1`, `node rust/sitara-core/bench/bench_parity.mjs` in `wasm-node` and `SITARA_FORCE_JS=1`):

| Operation | Baseline | Sitara v7.0.0 (`wasm-node`) | Speedup / Notes |
| --- | --- | --- | --- |
| **10k Fuzzy Library Search** | `42,428.43 µs` *(JS linear)* | **`5.89 µs/op`** *(v6 WASM `6.72 µs`)* | **`7,203.55×`** |
| **100k Library Index Search** | `19,526.85 µs` *(linear)* | **`6.44 µs/op`** *(v6 WASM `7.50 µs`)* | **`3,030.61×`** |
| **48×48 OKLCH Palette Extraction** | `1,283.83 µs` JS / `122.13 µs` v6 | **`36.81 µs/op`** | **`34.9×` vs JS · `3.32×` vs v6** *(unit limit `<100 µs` PASS)* |
| **TTML 200-Line Syllable Parse** | `1,232.89 µs` v6 / `1,025.40 µs` JS | **`682.58 µs/op`** | **`1.81×` vs v6 · `1.50×` vs JS** |
| **LRC 400-Line Timed Parse** | `1,167.09 µs` *(legacy JS)* | **`968.31 µs/op`** | **`1.21×` faster** |
| **32×256-pt FFT + LUFS + Beat** | `1,309.25 µs` *(JS)* | **`659.88 µs/op`** | **`1.98×` vs JS** |
| **Active-Line Binary Search** | `1.21 µs` *(O(N) scan)* | **`0.24 µs` JS · `0.45 µs` WASM** | **`5.15×` / `2.69×` faster** |
| **Binaryen v134 WASM Payload** | `362,071 B` *(unoptimized)* | **`317,250 B`** *(`−12.4%`)* | `wasm-opt -O4 --enable-simd` |

- **Rust Unit Tests (`sitara-fast-anything`)**: `cargo test --release` **`17/17` PASS** (`0.18s`); `--features wasm` **`18/18` PASS** (`0.15s`).
- **Native Rebuilds Synced Locally**: `desktop/src/main/resources/native/linux-x86_64/libsitara_core.so` (`582K`, verified live via OpenJDK 21 across all 10 `SitaraNativeCore` exports) and `app/src/main/jniLibs/{arm64-v8a (549K), x86_64 (607K), armeabi-v7a (400K)}/libsitara_core.so` (`cargo-ndk 4.1.2` + NDK `27.2.12479018`, 16 KB ELF alignment).

## Multi-Platform QA & Visual Critic Remediation Log (`sitara-gradle-qa`)

- **Gradle Unit & UX Verification**: `ktlint 1.8.0` clean (`0` errors), `:core:common:test`, `:core:designsystem:testDebugUnitTest`, `:feature:player:testDebugUnitTest`, `:desktop:test` ALL PASS, `:desktop:runDesktopUxAgent` **`10/10` journeys / `0` findings / `jni=Rust Native SIMD`**, `:desktop:renderDesktopScreenshots` `7/7` `2880x1800` PNGs.
- **Playwright Web & Smart TV QA**: `_site/` staged identically to `pages.yml`; `console_errors=0`, `page_errors=0`, `failed_reqs=0`, `overflow=0` across Homepage (`1440x900` dark/light & `390x844` mobile), Web Studio (`dark`, `stage`, `eq`, `light`, `cinema`, `mobile`), and Smart TV (`1920x1080` dark/light/cinema) with `backend=wasm-web`.
- **Visual Critic Loop (Frame-Only Audit vs `DESIGN.md`)**:
  - **Pass 1 (`16` Web/Brand + `7` Desktop = `23` frames)**: Flagged overlapping iPhone/desktop elements & clipped `Smart TV` text in `banner-*.svg`; CSS transition lag causing muddy sidebar active pills, invisible SVG states & collapsed right-rail voids in Web Studio; dark cards in Light gallery & mobile hero trailing `·`; missing Colab Bengali TTF causing tofu boxes in Desktop Lyrics/Cinema/Poster Studio; misaligned `EqualizerCurveCanvas` over `Preamp`; Desktop TV overscan `< 5%` & white focus rings; nested bordered slabs and missing ivory circular Play/Pause disc.
  - **Remediation & Confirmation Passes 2–4 (`24/24 PASS · 0 POLISH · 0 FAIL`)**:
    - **Pass 2 Confirmation**: Fixed Pass 1 defects across Brand SVGs, `site/studio/studio.css`, `site/index.html`, `site/styles.css`, `site/app.js`, `site/tv/tv.css`, `DesktopTheme.kt`, `DesktopStage.kt`, `DesktopUi.kt`, `DesktopPosterExporter.kt`, and `DesktopTvMode.kt` with `Lohit-Bengali` / `NotoSansBengali` rendering, confirming Brand Kit (`4/4` PASS), Web Studio (`6/6` PASS), Homepage (`3/4` PASS), Smart TV (`2/3` PASS), and Desktop (`3/7` PASS).
    - **Pass 3 Confirmation**: Fixed `Vocal reduction` `0%` thumb dot (`DesktopTheme.kt`), unclipped 6-row Poster Studio lyric picker (`DesktopStage.kt`), Taste DNA bottom dock clearance (`DesktopUi.kt`), Desktop TV `Quick picks` clearance (`DesktopTvMode.kt`), Smart TV Light drop-shadow halos and exclusive focus (`site/tv/tv.css`, `site/tv/tv.js`), and Homepage Light 3rd card mask clearance (`site/styles.css`), confirming `5/6` PASS and surfacing a vertical-squeeze regression on the Desktop TV hero CTA pills.
    - **Pass 4 Confirmation**: Expanded the Desktop TV hero banner to `216.dp` (`164.dp` cover) with explicit `44.dp` `TvActionButton` pills and secondary hairline borders (`DesktopTvMode.kt`), verified `ktlint` (`0` errors), `:desktop:test`, and `:desktop:runDesktopUxAgent` (`10/10` journeys, `0` findings, `jniBackend = Rust Native SIMD`), and passed Frame-Only Visual Critic Pass 4 (`critic-pass4-confirm`: **PASS · 0 defects**), bringing the complete 24-frame visual suite to **24/24 PASS · 0 POLISH · 0 FAIL**.
