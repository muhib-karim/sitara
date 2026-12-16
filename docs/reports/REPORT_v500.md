# v5.0.0 Release Report: Multi-Platform Flagship Upgrade, Binaryen v122 Rust WASM/JNI, AutoEQ, SponsorBlock & Visual Hardening

Date: 2026-12-16. Baseline: `v4.0.0` NOVA (`a06e4f1`). Release train: **Sitara v5.0.0** across Android (`:app` `versionCode = 50`, `:feature/*`, `:core/*`, `:source/*`), Desktop (`:desktop` `packageVersion = "5.0.0"`), Web Studio PWA (`site/`, `site/studio/`, `sitara-studio-v8`), Brand Kit v5.0 (`docs/assets/**`), and Rust SIMD128 + JNI core (`rust/sitara-core` v5.0.0).

## Summary Outcomes

1. **100k Rust Acceleration (`rust/sitara-core` v5.0.0)**: Added `LibraryIndex::from_packed_records` with zero-allocation bitset deduplication and stack candidate buffers, plus `StudioDspChain` (`10`-band RBJ EQ + preamp + limiter + Mid/Side spatial + `120 Hz` mono bass + Warmth + `LR4` Sitara Sing + BS2B Crossfeed) and multi-OS `SitaraNativeCore` JNI loading (`linux-{x86_64,aarch64}`, `macos-{aarch64,x86_64}`, `windows-x86_64`, Android ABIs). Switched WebAssembly post-optimization from legacy `wasm-opt 108` (which corrupted `__wbindgen_init_externref_table`) to **Binaryen v122 `-O4`**, delivering **`308,443 B`** `wasm-pkg-web` & `wasm-pkg-node` binaries verified under live Node v22 and Chromium.
2. **Feature Completeness Across BitChord / Metrolist / Meld / Spotify / Tidal / Apple Music Parity Bar**:
   - **Audio & Practice**: Added `AutoEqProfile` compensation curves (`Harman Reference`, `AirPods Pro 2`, `Sony WH-1000XM5`, `HD 600`/`650`, `Blessing 3`, `EarPods`, plus Desktop `DT 770 Pro`, `ATH-M50x`, `Sundara`), Android API 33–34 hardware route detection (`USB_DAC`, `WIRED_HEADPHONES`, `BLUETOOTH_LDAC`/`APTX`/`AAC`), 3 `PlayerArtStyle` modes (`Floating Sleeve`, `Full-Bleed`, `Vinyl`), Desktop `MpvIpcAudioBackend` (`mpv` Unix socket + Windows named pipe) with LUFS/headroom metering, and Web Studio `WasmStudioDspChain`.
   - **SponsorBlock, Imports, Discord & LAN Jam v2**: Shipped privacy-preserving SHA-256 prefix `SponsorBlockClient` & `DesktopSponsorBlock` with scrubber markers and auto-skip across all 3 platforms; `SpotifySource.readTrack` (`ImportSource.SpotifyTrack`), PLS & XSPF parsers, and `Semaphore(6)` concurrent matching; Sitara Connect `/api/jam` (protocol v2) + Web Studio `BroadcastChannel` LAN Jam (`Host` / `Join` / `Leave`); and Desktop `DesktopDiscordRpc`.
3. **Production Codebase Metrics (Measured at v5.0.0)**:
   - Core & Sources (`core/*/src/main` + `source/*/src/main`): `44` files (`7,560` lines)
   - Android UI (`app/src/main` + `feature/*/src/main`): `15` files (`4,994` lines)
   - Desktop (`desktop/src/main`): `12` files (`3,785` lines)
   - Web (`site/`, excl. `site/studio/pkg/`): `12` files (`3,449` lines)
   - **Strict `main` production (`.kt/.js/.css/.html`)**: **`83` files, `19,788` lines** · **`7,187` Rust lines** (`9` files) · **`23,284` Kotlin test lines** (`168` test files)

## Verified Cloud Hardware Benchmarks

Measured on `sitara-v5-desktop-web` using live OpenJDK 21 (`JniProbe` over `libsitara_core.so`, `JNI_BACKEND=Rust Native SIMD`) and Node v22 (`node rust/sitara-core/bench/bench_parity.mjs` in both `wasm-node` and `SITARA_FORCE_JS=1` parity mode):

| Operation | Baseline | Sitara v5.0.0 | Speedup |
| --- | --- | --- | --- |
| **100k OpenJDK 21 JNI Search** (`SitaraNativeCore` + `libsitara_core.so`) | `265,473.44 µs` *(JVM `FuzzySearch`)* · `28,214.62 µs` *(JVM `contains`)* | **`2.60 µs`** | **`102,060.0×`** *(vs Fuzzy)* |
| **10k Rust WASM Fuzzy Search** (`wasm-node`) | `38,075.96 µs` *(unindexed JS)* · `2,099.95 µs` *(legacy)* | **`5.59 µs`** | **`6,811.49×`** |
| **100k Rust WASM 3-Gram Search** (`wasm-node`) | `19,209.07 µs` *(linear scan)* | **`4.24 µs`** *(JS 3-gram `7.73 µs`)* | **`4,531.05×`** |
| **48×48 OKLCH Palette Extraction** (`wasm-node`) | `935.19 µs` *(JS)* | **`104.05 µs`** | **`8.99×`** |
| **32×256-pt Radix-2 FFT + LUFS + Beat** (`wasm-node`) | `1,237.34 µs` *(JS)* | **`624.41 µs`** | **`1.98×`** |
| **Bangla 6-Script Transliteration** (`wasm-node`) | — | **`4.74 µs / line`** | Zero-alloc |
| **Live JNI Studio DSP + 24-band Spectrum** | — | **`spec_len=28`, `rms=0.1343796`** | `HarmonicKey(8A, A minor, 176)` |

## Multi-Platform Packaging & Verification Matrix

- **Rust Unit Tests (`sitara-v5-rust`)**: `14/14` PASS (`--release`) + `15/15` PASS (`--release --features wasm`), `0` failed; native JNI `.so`/`.dll` builds compiled cleanly for Android (`arm64-v8a` `493K`, `armeabi-v7a` `355K`, `x86_64` `544K`), Linux `x86_64` (`519K`), and Windows `x86_64` (`1.1M` `sitara_core.dll`).
- **Kotlin Lint (`ktlint 1.8.0`)**: `0` errors across all Android (`app`, `core`, `feature`, `source`) and Desktop (`desktop/src/**/*.kt`, `*.kts`) sources after all code/UI fixes.
- **16 Non-Desktop Module Suites (`sitara-v5-android`)**: **`946 / 946` PASS** (`0` fail, `0` error, `0` skipped: `core/common=38`, `core/data=155`, `core/designsystem=51`, `core/model=67`, `core/player=350`, `feature/home=12`, `feature/library=12`, `feature/player=21`, `feature/search=11`, `source/api=6`, `source/fake=8`, `source/lyrics=101`, `source/scrobble=16`, `source/spotify=9`, `source/youtube=89`).
- **Desktop Suite & Packages (`sitara-v5-desktop-web`)**: **`21 / 21` PASS** `:desktop:test`; **`6 / 6`** `2880×1800` 2× Retina renders (`desktop_home_stage`, `desktop_cinema_lyrics`, `desktop_signal_path`, `desktop_equalizer`, `desktop_poster_studio`, `desktop_taste_dna`); **`Sitara-linux-x64-5.0.0.jar`** (`44,389,840 B` / `42.3 MiB`) and **`sitara_5.0.0_amd64.deb`** (`61,242,026 B` / `58.4 MiB`).
- **Android App, Roborazzi & APKs (`sitara-v5-android`)**: **`508 / 508` PASS** (`:app:testDebugUnitTest` + `:app:verifyRoborazziDebug`) with **`201`** recorded Roborazzi PNG baselines and **`sitara-v5.0.0.apk`** (`8,028,033 B` / `7.7 MiB` R8 APK w/ 3 ABIs; `app-debug.apk` `27,405,978 B`).
- **Playwright Chromium Web Audit (`sitara-v5-desktop-web`)**: Verified against staged `_site/` (`site/` + `docs/assets/` + `docs/screenshots/`): `WEB_AUDIT_GREEN backend=wasm-web gl_home=True gl_studio=True overflows=(0,0,0,0) errors=0 fails=0`, plus `4/4` Retina Web PNGs (`web_home_desktop`, `web_studio_desktop`, `web_studio_light`, `web_studio_cinema`).
- **Independent Visual QA Loop (3 Subagent Audit Passes)**:
  - Initial 23-PNG audit flagged `9 PASS · 11 POLISH · 3 FAIL` (`desktop_equalizer`, `web_home_desktop`, `web_studio_light`).
  - Fixes included raising `Modifier.glass` ceiling to `0.92f` + dark `dockTint = 0.86f` (`search_dark` `"Lumen Drift"` contrast `4.51:1 -> 5.69:1–7.02:1`), white backing on light `"Featured"` pill (`5.62:1`), inactive lyric contrast `>= 4.5:1` across Android/Desktop/Web, 2-line `PinnedTile` detail in Library, compact Desktop `EqualizerStage` (`5×2` AutoEQ grid + full bottom cards), deduplicated `"Lyrics · LRCLIB · Sitara Sync"`, dark `--accent: #874b00` (`5.49:1–6.87:1`) & Obsidian emblem squircle in Web Light Mode, and clean `banner.png`/`poster.png` typography.
  - Final re-audits confirmed **`23 / 23 PASS · 0 POLISH · 0 FAIL`**.
- **Security & Hygiene**: Verified post-final-edit staged `_site/` Playwright Chromium check, clean-source `gitleaks` (`0` leaks found), zero committed binaries/secrets, and unchanged Room schema baselines (`core/data/schemas/*.json`).
