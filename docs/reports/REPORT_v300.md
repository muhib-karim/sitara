# v3.0.0 APEX report: Multi-platform Liquid Glass, GPU shaders, Signal Path, TTML karaoke & Poster Studio

Date: 2026-12-07 (handoff docs updated 2026-12-09). Version: Android `3.0.0` (`versionCode = 30`), Desktop `3.0.0`, Web Studio PWA `sitara-studio-v4`. Annotated tag `v3.0.0` pushed at `44fd534` on `main`.

## Where it started

Following `v1.0.0` (`f3b69de`, Android-only) and the v2.1/v2.2 multi-platform Liquid Glass foundations (`df2aefe..010e783`, plus CI optimization `73e6127`), v3.0.0 APEX unified Android, Desktop (`:desktop`), and Web Studio (`site/studio/`) onto a cohesive GPU-accelerated Liquid Glass architecture with audiophile telemetry, word-synced TTML karaoke, and high-DPI sharing tools.

## What changed (`73e6127..44fd534`)

### 1. Core audiophile DSP, TTML lyrics & telemetry (`bc5448f`)
- **5-Node Signal Path & 1-Tap Pure Bypass**: Added `AudioSignalPath`, `SignalNode`, `BitExactVerdict` (`:core:model`) and `AudioSignalPathBuilder` (`:core:player`), wired live bypass into `SoundAudioProcessor` and `PlaybackService`, and persisted `pureBypass` in `SettingsCodec`. Lossy codecs (`OPUS`, `AAC`) report `SignalNodeStatus.PROCESSED` on Source so audiophile badges remain accurate.
- **Zero-Cloud Sonic DNA**: Added `SonicDna` (`:core:model`) computing listening archetypes, circadian distribution, diversity, and top artist loyalty entirely on device.
- **TTML & Multi-Provider Lyrics Waterfall**: Added `TtmlParser` (word/syllable timing and duet alignment), `SimpMusicLyricsProvider`, and `BetterLyricsProvider`, wired into `LyricsSources` concurrent waterfall.

### 2. Android AGSL optics, stage, Cinema Mode & Vinyl Poster Studio (`8802731`)
- **AGSL Liquid Glass & Artwork Mesh**: Added API 33+ `LiquidGlassShader` (refraction, dispersion, Fresnel sheen) and smoothstep `ArtworkMesh` (`:core:designsystem`), plus `AudioPipelineSheet` (5-node photon rail drawn via `drawBehind` with zero `IntrinsicSize.Min` around `FlowRow`), 10-foot `CinemaStage`, and 4-style `LyricShare` (`Artwork`, `Colour`, `Light`, `Vinyl` with full-bleed `drawRect` ambient glow).
- **Dock & layout fixes**: Sealed collapsed Mini-Player/Tab-Bar bottom scrim and dark glass tint in `PlayerSheet` and `Glass` to eliminate scrolled cover bleed; tightened `StatsRange` chip spacing in `StatsScreen`; preserved TalkBack stream descriptions in `PlayerControls`; refreshed 200+ Roborazzi baselines including `audio_pipeline_dark.png` and `lyric_card_vinyl_dark.png`.
- Bumped Android `versionName = "3.0.0"` and `versionCode = 30`.

### 3. Desktop SkSL Liquid Glass, Skia Poster Exporter & 2x Retina harness (`cebcf07`)
- **SkSL Shaders & Optics**: Added `DesktopShaders.kt` (4-node SkSL ambient shader, Fresnel glass pills, travelling segmented tab lens) and fixed dark-mode `activeGlassFill.copy(alpha = 0.5f+)` washes across Search, right-rail tabs, timing controls, Sonic DNA badges, and Signal Path footer.
- **Pure-Skia Exporter & Harness**: Added `DesktopPosterExporter.kt` (Skiko 0.156 `Gradient`/`PathBuilder`, 4 poster styles + Taste DNA PNG export) and `DesktopScreenshotHarness.kt` (`:desktop:renderDesktopScreenshots` producing 5 deterministic `2880×1800` 2x Retina captures).
- **Layout & Packaging**: Switched Sonic DNA hero badges and top artists to wrapping `FlowRow` (preventing right-edge clipping), raised modal overlay scrims (`0.78f`) & dark modal surfaces (`0.95f`), bumped `packageVersion = "3.0.0"` / `APP_VERSION = "3.0.0"`, and declared bundled JVM/TLS modules (`jdk.crypto.ec`, `java.instrument`, `java.logging`, `java.naming`, `java.prefs`, `jdk.unsupported`) for native `.deb`/`.dmg`/`.msi` builds.

### 4. WebGL2 Homepage & Web Studio PWA (`0375209`)
- **WebGL2 Ambient Stage**: Added `#version 300 es` ambient mesh renderer (`site/studio/shader.js`) and Canvas poster/DNA generator (`site/studio/poster.js`) with a unified floating Liquid Glass bottom dock, 5-node Signal Path + live Pure Bypass, Dual-Deck Equal-Power AutoMix, and isolated 10-foot Cinema Mode (`body.is-cinema` hides `.studio-app` and `.dock-shell` over the pure WebGL2 canvas).
- **Leak-Proof Per-Word Karaoke Sweep**: Replaced block-level and always-on `0%` gradients with 3 discrete states on `inline-block` `.karaoke-word` spans — unreached (`background-image: none`), `.is-sung` (solid `#ffffff`), and `.is-sweeping` (offset `--wf-a`/`--wf-b` stops, `background-repeat: no-repeat`) — eliminating leading-letter bleed on unreached words across wrapped lines in Homepage, Studio, and Cinema Mode.
- **Contrast & Homepage Polish**: Eliminated the neon-red right-pane seam, fixed pink-on-pink Heart/track contrast, added `[hidden] { display: none !important; }` so `Transliterate` hides cleanly on English tracks and reappears checked on non-Latin scripts, and anchored scroll-container `position: relative` so the top past lyric line never clips.

### 5. Documentation & showcase (`44fd534` + follow-up docs commit)
- Updated `README.md`, `CHANGELOG.md`, `AGENTS.md`, `PRODUCT.md`, `docs/ARCHITECTURE.md`, `docs/plan/PARITY.md`, `docs/PROJECT_BRAIN.md`, and committed flagship Android, Desktop, and Web showcase PNGs in `docs/screenshots/`.

## Verification evidence

All automated verification gates ran cleanly on an ephemeral T4 GPU cloud runner (subsequently terminated):
- **Lint & syntax**: `ktlint 1.8.0` clean across all Kotlin files; `node --check` clean on all 5 Web JS bundles.
- **Unit & Roborazzi tests**: All 10 module/Desktop test suites + all **508** `:app:testDebugUnitTest` cases + 200+ Roborazzi visual baselines (`verifyRoborazziDebug`) passed.
- **Builds**: `app-debug.apk` (25 MB) and Linux Desktop Uber JAR (`:desktop:packageUberJarForCurrentOS`, 43 MB) assembled cleanly.
- **Playwright Chromium WebGL2 audit**: `0` console errors, `0` page errors, `0` failed requests/404s, `overflow=0px` (1440×900 & 390×844), strictly monotonic karaoke sweep with `backgroundImage === "none"` on every unreached word, `Transliterate` hidden on English and restored on বাংলা.
- **Visual QA (13 updated renders across Android, Desktop 2x Retina, Web Desktop & Mobile)**: **11 PASS · 2 minor non-blocking POLISH · 0 FAIL**.
- **Security**: `gitleaks` reported `0` secrets/leaks.

## Not yet verified (on real hardware / GitHub Actions)

- **GitHub Pages & `v3.0.0` GitHub Release workflows**: Both `main` (`44fd534`) and tag `v3.0.0` are pushed, **but** as of `2026-12-09`, live GitHub Pages (`https://muhib-karim.github.io/sitara/`) still serves the earlier `2026-12-07 12:09 GMT` build and GitHub Releases still stops at `v1.0.0`. Check private-repo Actions minutes/billing or runner logs on `pages.yml` and `release.yml`, then re-run both workflows to publish v3.0.0 Pages and signed multi-platform release binaries.
- **Physical devices & residential IP**: Live YouTube Music playback/bot-check recovery on residential networks, Android Auto head unit, Glance widget on Pixel/Samsung launchers, Bluetooth/lock-screen controls, native `.dmg`/`.msi`/`.deb` desktop installation with `mpv`, and native Bangla wording review remain unchecked on physical hardware.

## Post-v3.0.0 Extreme Optimization & Live Rust WASM Pass (2026-12-15)

Following `8035c58` (`rust/sitara-core` crate + hot-path fixes), a full-stack optimization and production-hardening pass reduced production source code by **52.9%** (`-33,861` lines) with zero features or tests removed:

| Component | Before (`8035c58`) | After | Delta |
| --- | ---: | ---: | ---: |
| Core & Sources (`core/*/src/main`, `source/*/src/main`) | `20,080` (`146` files) | `12,397` (`146` files) | `-38.3%` (`-7,683`) |
| Android UI (`app/src/main`, `feature/*/src/main`) | `14,465` (`58` files) | `8,381` (`18` files) | `-42.1%` (`-6,084`) |
| Desktop (`desktop/src/main`) | `14,929` (`10` files) | `4,864` (`10` files) | `-67.4%` (`-10,065`) |
| Web (`site/`, excl. `pkg/`) | `14,493` (`10` files) | `4,464` (`12` files) | `-69.2%` (`-10,029`) |
| **Total Production (`.kt/.js/.css/.html`)** | **`63,967`** (`224` files) | **`30,106`** (`186` files) | **`-52.9%` (`-33,861`)** |

- **Live Compiled Rust WebAssembly**: Built `site/studio/pkg/sitara_core_bg.wasm` (`194 KB` fat-LTO) + `sitara_core.js` (`18 KB`), cached in `sitara-studio-v5`, and verified `backend === "wasm-web"` inside headless Chromium Web Studio (`1,785.8×` faster 10k fuzzy search vs JS / `65.7×` vs legacy; `2.50×` faster 32×256-pt FFT+LUFS+beat DSP; 100% parity against `SITARA_FORCE_JS=1`).
- **All Visual Polish Resolved (14/14 PASS · 0 POLISH · 0 FAIL)**: Fixed `stats_dark.png` `All time` chip clipping (`91 px` right margin), Desktop frame-1 `Lyrics` active lens pill (`drawBehind`), Desktop Signal Path / Poster Studio modal opacity (`0.84f`/`0.97f`), and Web Studio active track-row + inline Heart contrast.
- **Full 7-Gate Verification**: `ktlint 1.8.0` clean; `cargo test --release` (7/7) + `bench_parity.mjs` + `node --check`; all 17 Gradle module/Desktop suites; all 508 Android `:app:testDebugUnitTest` + 200+ Roborazzi baselines; `app-debug.apk` (`25 MB`), R8 `app-release-unsigned.apk` (`6.3 MB`), and `Sitara-linux-x64-3.0.0.jar` (`42 MB`); 5× 2× Retina Desktop renders + 8× 2× Retina Playwright Chromium renders; `gitleaks` (`0` leaks); 34 stale internal scratchpads pruned and `README.md` upgraded.
