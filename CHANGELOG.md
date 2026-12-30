# Changelog

All notable changes to Sitara are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- **Every release, everywhere, automatically (mandatory distribution rule)**: Added `tools/publish_stores.py` (plus unit tests in `tools/test_publish_stores.py`), `site/stores.json` as the machine-readable channel registry, `docs/DISTRIBUTION.md`, the `publish-stores` job in `.github/workflows/release.yml`, and the re-runnable `Publish Stores` (`workflow_dispatch`) workflow. Every `v*` tag now fans out to GitHub Releases, Pages AltStore/Obtainium feeds, the in-repo Homebrew tap, a release-attached Scoop manifest, and Komi Store discovery with zero secrets, and automatically opens/submits F-Droid (GitLab MR), IzzyOnDroid (Codeberg issue), WinGet PR, AUR push, and Chocolatey push as soon as their repo secret exists. Flathub's policy forbids AI-automated PRs, so the release attaches a ready `app.sitara.music.flathub.yml` manifest for a human submission; official `homebrew-cask` waits on Developer ID notarization + repository notability (tap is live). Generated per release: `sitara-scoop.json`, `PKGBUILD`/`SRCINFO`, `sitara.<ver>.nupkg`, `app.sitara.music.flathub.yml`, and `distribution-report.json`.
- **Distribution banners & channel UI**: Added a top `#distribution-banner` ribbon and `#stores` section (rendered from `site/stores.json`) to the homepage, the README distribution banner and channel matrix, and highlighted the rule in `AGENTS.md` with a prominent note in `docs/PROJECT_BRAIN.md`.

### Clarified
- **Obtainium** (live via `site/obtainium.json` + signed release APK) and **Komi Store** (indexed from GitHub release binaries) are supported distribution channels; **Morphe** is an Android bytecode patcher, not an app store, and is recorded as not-a-store.
- **Vendor consoles** (Snap Store, Google Play, App Store/TestFlight, Amazon Appstore, Samsung Galaxy Store, Huawei AppGallery) require account onboarding and are reported as `manual` by the release summary until onboarded.

## [8.1.1] - 2026-12-27

### Fixed
- **Linux DEB ships a runnable bundled ffmpeg**: the packaged decoder in `opt/sitara/lib/app/resources/bin/ffmpeg` is now forced to mode 0755 inside the unpacked package before it is repacked, and the release step fails closed unless the DEB listing shows `-rwxr-xr-x`. v8.1.0 shipped it non-executable, which left installed Linux users without the bundled decoder.
- **iOS `SignalPathSheet` Pure Direct toggle stability**: Isolated 15 Hz `store.telemetry.lufs` observation into a dedicated `SignalTelemetryCaption` leaf view, stabilized `CarbonToggleRow` switch layout with `.toggleStyle(.switch).fixedSize()`, and hardened XCUITest `playback_transport` with `isHittable` waits and pre-dismiss failure screenshots.
- **Rust `Cargo.lock` parity**: Removed orphaned `serde`/`serde_json` entries from `rust/sitara-core/Cargo.lock` and bumped `Cargo.toml`/`Cargo.lock` to `8.1.1` so `cargo --locked` rebuilds cleanly.
- **Full `v8.1.1` cross-platform parity & validator**: Synced iOS, Desktop, Rust, Web (`sitara-studio-v15`), AltStore, Homebrew, WinGet, Flatpak, F-Droid, Fastlane changelog `82.txt`, and `site/stores.json` to `8.1.1` (build `82`), and hardened `tools/update_packaging.py --validate` to verify source files against manifests.
- **Brand kit, badges & dedicated store repos**: Upgraded two-tone Pearl + Starlight Gold logo, adaptive dark/light wordmarks, banners, architecture & benchmark posters, new Store Distribution banner, `1280×640` `social-preview.png`, uniform `28px` WCAG-AA+ inline-icon badges (replacing unreadable white-on-gold pills), one-tap Obtainium redirect link, and dedicated auto-synced `muhib-karim/homebrew-sitara` tap & `muhib-karim/scoop-sitara` bucket.

## [8.1.0] - 2026-12-19

**Sitara v8.1.0** delivers production-grade distribution, bundled native Desktop audio, cryptographic build provenance, and turnkey package-manager & field-testing infrastructure across all 8 platforms:
- **Signed & F-Droid-Reproducible Android APK**: Disabled Google's encrypted `DependencyInfoBlock` (`0x504b4453`) via `dependenciesInfo { includeInApk = false; includeInBundle = false }` in `app/build.gradle.kts`, added automated APK Signing Block verification (`tools/field_test.py apk-audit --require-signed`), plus Fastlane metadata (`fastlane/metadata/android/en-US/`), `packaging/fdroid/app.sitara.music.yml`, and `site/obtainium.json`.
- **Keyless SLSA Provenance & Opt-In Signing**: Added `actions/attest-build-provenance@v2` across Android, Desktop (Linux/macOS/Windows), iOS, and SDK release jobs, plus opt-in Apple Developer ID notarization & Windows Authenticode hooks documented in `docs/RELEASE_SIGNING.md`.
- **Bundled Native Desktop Audio & Native Installers**: Added `appResourcesRootDir`, `java.desktop` jlink module, generated `sitara.ico` / `sitara.icns` icons, macOS `bundleID` / Windows `upgradeUuid` / Linux DEB `Recommends: mpv`, bundled-first `DesktopBinaryLocator`, and new `FfmpegJavaSoundAudioBackend` driving live 48 kHz PCM through `SitaraNativeCore.processStudioChain` & `analyzeSpectrum`. Release installers bundle `mpv.exe` (Windows) and static `ffmpeg` (macOS arm64 & Linux x86_64, with Linux DEB `Recommends: mpv`), smoke-tested via `tools/field_test.py desktop --null-audio` in CI.
- **Package Managers & Field Testing**: Added Homebrew Tap (`Casks/sitara.rb`), Winget `1.9.0` manifests (`packaging/winget/`), Flatpak/AppStream (`packaging/flatpak/`), `tools/update_packaging.py` (`--sync` & `--validate`), and physical-device test runner/protocol (`tools/field_test.py`, `docs/FIELD_TESTING.md`).

## [8.0.0] - 2026-12-19

**Sitara v8.0.0** — full-codebase lean compaction (**`−52.1%`**, `68,509 → 32,789` editable LOC across `353 → 168` files) with 100% feature, baseline, and test parity across all 8 platforms, `256 KB` Binaryen v134 SIMD128 WASM, `WOFF2` webfont delivery (`−65.9%`), live **Multi-Platform Download Hub** on GitHub Pages, refreshed `v8.0.0` adaptive Brand Kit, and AutoMix / PlaylistImports reliability fixes.

### Added & Elevated

- **Interactive Multi-Platform Download Hub (`site/index.html`, `site/styles.css`, `site/app.js`)**: Added OS-aware `#downloads` grid (iOS IPA + AltStore feed, Android APK, macOS DMG/JAR, Windows MSI/JAR, Linux DEB/JAR, Web Studio PWA & Smart TV Web), checksum & native SDK bar, framed `poster.png` and `benchmarks.png` visual showcase plates, `fetchpriority="high"` LCP cover optimization, `loading="lazy"` gallery assets, and `scope="col"`/`scope="row"` table semantics.
- **Brand Kit v8.0.0 (`docs/assets/brand/`, `.github/assets/`)**: Re-rendered 2× HiDPI adaptive dark/light banners (`3200x1040`), eight-surface architecture poster (`3200x2480`), measured speedup & lean-compaction chart (`3200x1520`), and `Download v8.0` CTA pill using real Inter, DejaVu Sans Mono, and Noto Sans Bengali webfonts.
- **GitHub Pages & AltStore v8.0.0 Feed**: Bumped `site/studio/sw.js` to `sitara-studio-v13`, added `8.0.0` (`buildVersion: "80"`) entry to `site/altstore.json`, and synced all 8 platform versions (`versionCode = 80` / `versionName = "8.0.0"`, `MARKETING_VERSION = 8.0.0`, `packageVersion = "8.0.0"`, `rust/sitara-core 8.0.0`).

### Changed, Optimized & Fixed

- **52.1% Lean Codebase Compaction (`docs/reports/REPORT_v800_PERF_LEAN.md`)**: Compacted Kotlin tests (`−72.7%`), UX agents (`−67.7%`), Desktop (`−65.8%`), iOS (`−59.6%`), Python tools (`−58.8%`), Web (`−43.2%`), Rust (`−40.9%`), and Kotlin prod (`−23.3%`) while preserving `1,474` Kotlin `@Test`s, `204/204` Roborazzi PNG baselines, `43/43` Python tests, `14/14` `SitaraCoreTests`, and `80/80` cross-surface UX journeys.
- **WASM & Webfont Efficiency**: Stripped `serde`/`serde_json` from WASM build (`317,250 B → 262,573 B`, **`−17.2%`**) and converted 6 Inter TTFs to WOFF2 (`2,053,748 B → 699,980 B`, **`−65.9%`**).
- **Android Reliability & CI Hardening**: Fixed `Crossfader.handOver` / `readyPlan` incoming item seek and initial `AudioTrack` warmup lag (`AutoMix max_phase_error = 0.0292`), restored `LibraryScreenKt` facade filename for release baseline profiles (`cold_start_ms = 1,470 ms`), guarded `PlaylistImports.cancel()` against late calls after `Phase.Done`, fixed Swift 5.9 type-check/autoclosure expressions in `SitaraEngine.swift`, and added Robolectric GCS mirror + M2 cache in `.github/workflows/ci.yml`.

## [7.0.0] - 2026-12-18

**Sitara v7.0.0** — expands to an **eight-surface open-source music studio** by launching the **Native iOS & iPadOS Flagship App** (`ios/`, `app.sitara.music`, `version 7.0.0` build `70`) alongside **Fast Anything** Rust/WASM kernel optimization, **Ponytail** cross-stack code minimalism (`−37.5%` LOC across audited Rust/Swift/Kotlin/JS modules), canonical **`DESIGN.md`** Carbon Studio & Archival Gallery Paper unification, and multi-platform release checksums & AltStore distribution.

### Added

- **Native iOS & iPadOS Flagship App (`ios/`, 5,479 Swift + Metal LOC after Ponytail slimming)**:
  - Expanded `rust/sitara-core` with `SitaraCore.xcframework` (`aarch64-apple-ios` + `aarch64-apple-ios-sim`), `SitaraStudioDspHandle`, `SitaraLibraryIndexHandle`, `include/sitara_core.h`, and `module SitaraCoreFFI`.
  - Built native iPhone floating dock & iPad `NavigationSplitView` UI (`SwiftUI`), Metal `AtmosphereShader`, zero-allocation 15 Hz CoreAudio PCM/Camelot tap (`SitaraAudioEngine`), 10-band EQ + AutoEQ + Sitara Sing + Bauer Crossfeed + Pure Direct, offline 6-script karaoke & RTL viewer, 4-style `ImageRenderer` Poster Studio, SponsorBlock, Backup v2 JSON, full EN/BN localization (`152` keys), `14/14` `SitaraCoreTests`, and autonomous `SitaraUxAgentUITests` + `ios-agent.mjs` (`ios-iphone-en-bn`, `ios-ipad-en`) CI wiring.
  - Added unsigned `.ipa` + `sitara-core-ios-xcframework-v7.0.0.tar.gz` + `SHA256SUMS.ios` release automation (`.github/workflows/ci.yml` & `release.yml`) and official AltStore/SideStore source feed (`site/altstore.json`).
- **v7.0.0 Adaptive Brand Kit & Release Packaging**: Added dark/light adaptive README banners (`banner-dark.png`, `banner-light.png`), architecture poster (`poster.png`), verified Colab benchmark chart (`benchmarks.png`), `sitara-core-native-${GITHUB_REF_NAME}.tar.gz`, and per-OS Desktop `SHA256SUMS.desktop-*` archives in `.github/workflows/release.yml`.

### Changed & Optimized

- **Fast Anything Core Optimizations (`rust/sitara-core` `4,480` src LOC, `−29.5%`)**:
  - `palette.rs`: Compile-time 256-entry `sRGB -> linear` lookup table, 8-step binary search inverse, 1-NR `fast_cbrt_pos`, and stack buckets cut 48×48 OKLCH extraction to **`36.81 µs/op`** in Binaryen v134 SIMD128 WASM (**`34.9×` vs pure JS**, **`3.32×` vs v6 WASM**), resolving the `< 100 µs` release unit test gate.
  - `search.rs` & `lyrics.rs` & `dsp.rs` & `translit.rs`: Unified UTF-8 arena + flat CSR trigram index (**`5.89 µs` / `7,203.55×`** 10k fuzzy search; **`6.44 µs` / `3,030.61×`** 100k search), zero-copy byte-slice LRC/TTML parsing (**`682.58 µs`** TTML, **`968.31 µs`** LRC), sparse active-band bitmask + shared `Biquad` (`659.88 µs` FFT+LUFS+beat), and ASCII fast-path table-driven transliteration (`−48.4%` LOC in `translit.rs`, `6.28 µs` Bangla line).
  - Optimized Web & Node WASM packages (`317,250 B` via Binaryen `wasm-opt 134 -O4 --enable-simd`), cross-compiled 16KB-aligned Android NDK `.so` libraries (`arm64-v8a`, `x86_64`) + `armeabi-v7a`, and bumped Desktop (`packageVersion = "7.0.0"`, `DesktopStore.APP_VERSION = "7.0.0"`) and Android (`versionCode = 70`, `versionName = "7.0.0"`).
- **Ponytail Code Discipline & Carbon Studio `DESIGN.md` Alignment (`−37.5%` audited LOC)**:
  - **iOS (`−48.8%` Swift LOC, `10,567 -> 5,407`)**: Shared `CarbonTheme` primitives, zero-alloc CoreAudio render path, `CarbonToggleRow` (`minWidth: 51, minHeight: 44`), static/UI-test backdrop guards, sentence-case UI copy, and Starlight Gold active rails.
  - **Desktop & Android TV/Player (`−31.6%` Kotlin LOC, `11,334 -> 7,756`)**: Unified `DesktopTheme` tokens (`#0E0F12`/`#FBF9F5`/`#F6CA70`/`#22C58B`), paused idle shader motion, `SitaraTvShell.kt` (`−55.2%`) & `:feature:player` deduplication preserving Roborazzi pixel parity and `0` `ktlint 1.8.0` violations.
  - **Homepage, Web Studio PWA & Smart TV Web (`sitara-studio-v11`, `−36.7%` across deduplicated JS)**: Visibility and `prefers-reduced-motion` RAF loop pausing (`createRenderLoop` across Homepage, Studio, and TV), Starlight Gold hairline accents, tactile `scale(0.97)` press states, Native iOS platform tab & verified Colab benchmark ledger.

## [Unreleased]

- *(Nothing pending ahead of v7.0.0 release.)*

## [6.0.0] - 2026-12-16

**Sitara v6.0.0** — open-source seven-surface flagship redesign across **Android Phone/Tablet/Auto** (`versionCode = 60`), **Android TV Leanback** (`SitaraTvActivity` / `SitaraTvShell`), **Desktop** (`packageVersion = "6.0.0"`, macOS/Windows/Linux), **Desktop Big-Picture TV Mode** (`DesktopTvMode`), **Homepage**, **WebGL2 Web Studio PWA** (`sitara-studio-v9`), and **Smart TV 10-Foot Web App** (`site/tv/`), replacing generic chrome with the **Carbon Studio** (`#08080A` / `#111114`) & **Archival Gallery Paper** (`#F6F5F2` / `#FFFFFF`) design system, `10` bespoke `512x512` editorial photographs, a flat ivory acoustic emblem, and **32/32 Visual QA PASS (`0 POLISH · 0 FAIL`)**.

### Added

- **Living-Room TV Trio Across Android, Desktop & Web**:
  - **Android TV Leanback (`SitaraTvActivity`, `SitaraTvShell`, `tv_banner.xml`)**: Native `1920x1080` D-Pad spatial focus engine, featured hero card, un-dimmed carousels, Search/Library/Connect rail destinations, and `1080p` Cinema Lyrics stage (`tv_home_dark.png`, `tv_cinema_dark.png`).
  - **Desktop Big-Picture TV Mode (`DesktopTvMode`)**: Full-screen living-room SkSL TV mode with keyboard/remote focus ring (`desktop_tv_bigpicture.png`).
  - **Smart TV 10-Foot Web App (`site/tv/`)**: Standalone `1920x1080` D-Pad & Gamepad web experience (`index.html`, `tv.css`, `tv.js`) verified with live Playwright arrow/Enter/Escape transitions (`tv_web_home_1080p.png`, `tv_web_cinema_1080p.png`).
- **Editorial Photography & Flat Ivory Brand System**: Generated `10` deterministic `512x512` photographs (`site/assets/covers/`, `desktop/src/main/resources/covers/`, `app/src/debug/assets/covers/`, excluded from release APK) plus unified `#F5F5F7` split-orbital vector/adaptive drawables (`[18..90]` safe zone), `512x512` PNG icons, `1600x520` multi-device banner, and `1600x1240` seven-surface architecture poster.

### Changed & Polished

- **Carbon Studio & Archival Gallery Paper Overhaul (`32/32 PASS · 0 POLISH · 0 FAIL`)**: Aligned Web EQ canvas nodes strictly to DOM `.eq-fader-col` centers (`<= 0.75 CSS px` drift), removed shelf edge-mask darkening on Android TV & Smart TV Web, guarded Desktop `styledLine` word boundaries against trailing-space highlights, anchored Android `SyncedLyrics` top scroll at `active <= 3` so line 0 stays unclipped, tuned Android Tablet shelf spacing cleanly above the bottom-right MiniPlayer (`28px` clearance), balanced Android Equalizer spacing (`104px` clear above MiniPlayer while preserving `140dp` fader touch bounds), eliminated bottom-edge TV overscan slicing (`67px` clear margin), and removed inner clip truncation on homepage karaoke lines (full verification in [REPORT_v600.md](docs/reports/REPORT_v600.md)).
- **Verification**: Passed `1,484/1,484` Kotlin/Gradle tests (`946` module + `23` `:desktop:test` + `515` `:app` tests with `204` Roborazzi baselines), `ktlint 1.8.0` (`0` errors), all `8` Web scripts (`node --check`), Node v22 `PARITY_OK` (`4.17 µs` 100k WASM / `4.41 µs` 10k fuzzy), OpenJDK 21 live `JniProbe` (`1.82 µs` / `490,165.4×` vs JVM fuzzy), Playwright Chromium `WEB_AUDIT_GREEN` (`overflows=(0,0,0,0,0) errors=0 fails=0`), `gitleaks` (`0` leaks), and built `sitara-v6.0.0.apk` (`6.4 MiB`, `RELEASE_COVERS=0`), `Sitara-linux-x64-6.0.0.jar` (`42.6 MiB`), `sitara_6.0.0_amd64.deb` (`58.6 MiB`), `sitara-core-native-v6.0.0.tar.gz`, `sitara-core-wasm-v6.0.0.tar.gz`, and `SHA256SUMS`.

## [5.0.0] - 2026-12-16

**Sitara v5.0.0** — production-grade multi-platform release across **Android** (`versionCode = 50`), **Desktop (macOS, Windows, Linux)**, and **Web Studio PWA** (`sitara-studio-v8`), upgrading the fat-LTO Rust SIMD128/JNI core (`rust/sitara-core` v5.0.0), AutoEQ headphone profiles, SponsorBlock skipping, Spotify track resolution, multi-format PLS/XSPF imports, Desktop Discord RPC, LAN Jam v2, and refreshed v5.0 Brand Kit verified with **23/23 Visual QA PASS (`0 POLISH · 0 FAIL`)**.

### Added

- **Rust SIMD128 & Multi-OS JNI Acceleration (`rust/sitara-core` v5.0.0)**: Added `LibraryIndex::from_packed_records` with zero-allocation bitset deduplication (`2.60 µs` 100k OpenJDK 21 JNI search = `102,060.0×` vs JVM `FuzzySearch`; `4.24 µs` 100k WASM search = `4,531.05×` vs linear scan; `5.59 µs` 10k WASM fuzzy = `6,811.49×`), `StudioDspChain` (`10`-band RBJ EQ + preamp + soft limiter + Mid/Side spatial + `120 Hz` mono bass + Warmth + `LR4` Sitara Sing + BS2B Crossfeed), and Binaryen v122 `-O4` `308,443 B` SIMD128 WASM with `100%` parity JS fallback. Cross-compiled native `.so` / `.dll` artifacts for Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`), Linux `x86_64`, and Windows `x86_64`.
- **Audiophile AutoEQ, Hardware Routing & DSP Unification**: Added `AutoEqProfile` targets (`Harman Reference`, `AirPods Pro 2`, `Sony WH-1000XM5`, `Sennheiser HD 600`/`650`, `Moondrop Blessing 3`, `Apple EarPods`, `Studio Monitor`, plus Desktop `DT 770 Pro`, `ATH-M50x`, `Sundara`), Android API 33–34 hardware route detection (`USB_DAC`, `WIRED_HEADPHONES`, `BLUETOOTH_LDAC`/`APTX`/`AAC`), 3 `PlayerArtStyle` modes (`Floating Sleeve`, `Full-Bleed`, `Vinyl`), Desktop `MpvIpcAudioBackend` (`mpv` Unix socket + Windows named pipe) with LUFS & headroom telemetry, and Web Studio `WasmStudioDspChain`.
- **SponsorBlock, Multi-Format Imports & LAN Jam v2**: Added privacy-preserving SHA-256 prefix `SponsorBlockClient` & `DesktopSponsorBlock` with scrubber markers and auto-skip across Android, Desktop, and Web Studio; `SpotifySource.readTrack` / `ImportSource.SpotifyTrack`, PLS, XSPF, and concurrent (`Semaphore(6)`) playlist matching; Sitara Connect `/api/jam` (protocol v2) + Web Studio `BroadcastChannel` LAN Jam (`Host` / `Join` / `Leave`); and Desktop `DesktopDiscordRpc`.
- **Brand Kit v5.0 & Production Documentation**: Redesigned Obsidian Liquid Glass + Starlight Gold jewel `logo.svg`/`logo.png`, multi-device `banner.svg`/`banner.png`, 3-tier `poster.svg`/`poster.png`, frosted `btn-*.svg` action pills, self-hosted `Inter` webfonts (`site/assets/fonts/`), competitive parity matrix vs BitChord, Metrolist, Meld, Spotify, Tidal & Apple Music, and updated `.github/workflows/{ci.yml,release.yml}` (with full verification in `docs/reports/REPORT_v500.md`).

### Changed & Polished

- **Visual Craft & WCAG AA Hardening (`23/23 PASS · 0 POLISH · 0 FAIL`)**: Resolved all visual polish findings across 3 independent audit passes: raised `Modifier.glass` ceiling (`0.92f`) and mini-player `dockTint` (`0.86f`) to stop underlying text bleed in `search_dark` (`5.69:1–7.02:1`), fixed light-mode `"Featured"` pill white backing (`5.62:1`), lifted inactive Android/Desktop/Web lyric legibility (`>= 4.5:1` AA), expanded Library `PinnedTile` detail to 2 lines, balanced Desktop `EqualizerStage` (`5×2` AutoEQ grid + full visible bottom Practice/Sleep cards), deduplicated `"Lyrics · LRCLIB · Sitara Sync"`, darkened Web light `--accent: #874b00` (`5.49:1–6.87:1`), backed Web Studio emblem on Obsidian dark squircle, and fixed `banner.png` / `poster.png` typography.
- **Verification**: Passed `1,475/1,475` Kotlin/Gradle tests (`946` across `16` modules + `21` `:desktop:test` + `508` `:app` tests with `201` Roborazzi PNGs), `29/29` Rust crate tests, `ktlint 1.8.0` (`0` errors), OpenJDK 21 `JniProbe`, `WEB_AUDIT_GREEN` Playwright Chromium verification, `gitleaks` (`0` source leaks), and built `sitara-v5.0.0.apk` (`7.7 MiB`), `Sitara-linux-x64-5.0.0.jar` (`42.3 MiB`), and `sitara_5.0.0_amd64.deb` (`58.4 MiB`).

## [4.0.0] - 2026-12-16

**Sitara v4.0 NOVA** — unified Theme Engine 4.0 across Android, Desktop, and Web Studio PWA, flagship acoustic practice & DJ DSP powered by compiled Rust SIMD128 WASM and native Android/Linux JNI (`libsitara_core.so`), and an additional **50.0%** strict codebase compaction (`15,054` `main` lines vs `30,106` baseline; `-76.2%` vs `v3.0.0` `63,212`).

### Added

- **Theme Engine 4.0 Across All 3 Platforms**: Introduced Obsidian Dark (`#090A0D`), Warm Alabaster Light (`#FAF9F7`), Pure OLED (`#000000`), and Luminous Starlight Gold (`#F5B841` dark / `#9A5600` light) across Android, Desktop, and Web (`site/` + `site/studio/`), backed by 3 selectable `SurfaceMaterial` modes (`Liquid Glass`, `Studio Minimal`, `Pure OLED`) and OKLCH perceptual palette extraction (`fast_cbrt_pos`).
- **Sitara Sing, Bauer Crossfeed, Harmonic Camelot DJ & A–B Practice Loop**: Added `0–100%` Mid-Side vocal attenuation with 4th-order Linkwitz-Riley `190 Hz` mono bass preservation, Bauer binaural crossfeed (`Off` / `Natural` / `Studio` / `Open-back`), `1A–12B` Goertzel chromagram key + BPM detection (`HarmonicKey`, `SmartQueueDj.harmonicOrder`), and non-destructive `LoopRange` A–B practice repeat across Android, Desktop, and Web Studio.
- **Rust SIMD128 WASM + Native JNI (`libsitara_core.so`)**: Expanded `rust/sitara-core` (`5,554` lines, `11/11` tests) with 2-tier 3-gram search indexing (`5,275×` 10k fuzzy / `3,495×` 100k trigram), OKLCH extractor (`17.1×`), 6-script zero-alloc transliterator (`2.36 µs`), 4× True Peak + LR4 DSP (`2.12×`), and native `SitaraNativeCore` JNI binaries for Android (`arm64-v8a`, `armeabi-v7a`, `x86_64`) and Linux x64 Desktop, alongside `294 KB` SIMD128 WASM (`sitara-studio-v6`).

### Changed & Polished

- **50.0% Strict Codebase Compaction (`30,106 → 15,054` `main` lines, `0` tests deleted)**: Further deduplicated `core/*` + `source/*` (`-50.8%` to `6,104`), Android UI (`-47.0%` to `4,445`), Desktop (`-50.9%` to `2,388`), and Web (`-52.6%` to `2,117`) while expanding the Kotlin test suite to `22,559` lines (`939/939` module+Desktop + `508/508` Android `:app` tests green).
- **UI & Visual Craft (`10/10` Post-Polish Visual QA PASS)**: Switched Android `InlineLyricStrip` to a clean borderless strip below `PlayerControls`, added TalkBack `heading()` semantics on `ShareSheetContent`, centered Library `2×2+1` pinned grid, added unbroken Palette swatch rings & top-bar Cinema button, embedded Desktop dock AutoMix strip, unified Desktop `PhotonSignalPathModal` vertical spine into a continuous gapless photon beam, anchored Web Homepage `Light` toggle inline with nav links, aligned Web Studio drawer header actions horizontally, centered Web Signal Path beam (`left: 11.5px`), and smoothed Poster Studio line picker bottom mask.

### Added

- **Rust Acceleration Core (`rust/sitara-core`) & Live WebAssembly Runtime (`site/studio/pkg/`)**: Added fat-LTO Rust crate supporting C-ABI (`cdylib`/`staticlib` + `include/sitara_core.h`) and compiled production WebAssembly (`194 KB` `sitara_core_bg.wasm` + `18 KB` `sitara_core.js`, cached in `sitara-studio-v5`) for streaming Radix-2 FFT / gated RMS-LUFS / beat-flux DSP (`2.50×` speedup), LRC/enhanced-LRC/TTML parsing & O(log N) binary lookup (`3.7×–5.2×` speedup), and pre-indexed 10k-track fuzzy library search (`65.7×` vs legacy scan, `1,785.8×` vs unindexed JS fuzzy). Verified live (`backend: "wasm-web"`) in Chromium Web Studio.
- **Transparent Web Studio Bridge (`site/studio/sitara-core-bridge.js`)**: Automatically uses compiled WASM when present and falls back to 100%-parity pure JS (`SITARA_FORCE_JS=1`), adding `.ttml` drop support in Web Studio.
- **Shared Web Design Primitives (`site/glass.css`, `site/shared.js`)**: Extracted unified Liquid Glass optical tokens, theme/accent engine, SVG symbol sprite, and offline 6-script transliterator shared across Homepage and Web Studio.

### Changed

- **52.9% Production Codebase Reduction (`-33,861` lines, zero features or tests removed)**: Consolidated and deduplicated production code across every platform (`63,967 → 30,106` lines across `.kt/.js/.css/.html`, `-51.0%` including `.xml/.kts`; all `22,104` Kotlin test lines intact): Core & Sources (`20,080 → 12,397`, `-38.3%`), Android UI (`14,465 → 8,381`, `-42.1%`, `58 → 18` files), Desktop (`14,929 → 4,864`, `-67.4%`), and Web (`14,493 → 4,464`, `-69.2%`).
- **Production Repo Hygiene & Flagship Homepage**: Upgraded `README.md` with verified Rust WASM benchmarks, architecture diagram, and showcase gallery; pruned 34 obsolete internal development scratchpads/plans while preserving all ADRs, design specs, parity matrix, and release reports.

### Fixed

- **Final Multi-Platform Visual Polish (14/14 Visual QA PASS, 0 POLISH, 0 FAIL)**: Tightened `StatsScreen` range pill horizontal padding (`14.dp`) so `All time` clears the right viewport edge with a 91 px pure-black margin; switched Desktop `DesktopGlassSegmentedTabs` active pill to zero-recomposition `drawBehind` so `Lyrics` illuminates on frame 1; raised `PhotonSignalPathModal` & `LyricsPosterStudioModal` backdrop/tint opacity (`0.84f` / `0.97f`) to eliminate modal ghosting; darkened active Web Studio track rows and switched active inline Heart buttons to high-contrast white/crimson matching the Hero Heart.
- **Web Studio Hot-Path & Lifecycle Hygiene (`site/studio/studio.js`, `site/studio/shader.js`)**: Replaced O(N²) `getTrackById` playlist lookups with an O(1) `Map` index, eliminated 60fps O(N) lyrics scanning and `querySelectorAll` DOM thrashing via cached row/word references, batched track list DOM updates with `DocumentFragment`, fixed leaked LAN Connect `setInterval` timers on reconnect, added `AmbientShaderEngine.dispose()` WebGL teardown and `beforeunload` blob URL revocation, and reused a single 48×48 offscreen palette canvas.
- **Kotlin Core Allocation Hygiene (`MatchScore.kt`, `LibraryOrder.kt`)**: Hoisted `artistNames()` out of `.any {}` loops to eliminate O(A×B) repeated Unicode normalization, and deferred play-count map allocations in `LibraryOrder.kt` to only the sort modes that consume them.


## [3.0.0] - 2026-12-07

**Sitara v3.0.0 APEX** — full multi-platform Liquid Glass release across **Android**, **Desktop (macOS, Windows, Linux)**, and **WebGL2 Web Studio PWA**.

### Added

- **Multi-Platform Suite (`:desktop` & `site/studio/`)**: Native Compose Multiplatform Desktop app (macOS `.dmg`, Windows `.msi`, Linux `.deb`, and portable JAR) with live `mpv` JSON-IPC + fallback audio bridge, plus an installable WebGL2 Web Studio PWA with offline service worker and Web Audio API DSP.
- **GPU Shaders & Liquid Glass Craft**: API 33+ AGSL refraction/dispersion/Fresnel shaders and smoothstep artwork mesh on Android; SkSL 4-node ambient shader & Fresnel optical glass on Desktop; WebGL2 (`#version 300 es`) ambient mesh shader and unified floating Liquid Glass dock on Homepage and Web Studio.
- **5-Node Audiophile Signal Path & 1-Tap Pure Bypass**: Real-time signal chain telemetry (`AudioSignalPath`, `AudioSignalPathBuilder`) inspecting Source, 10-Band EQ, Spatial & Warmth, Limiter & AutoMix, and Audio Output with instant 1-tap Pure Bypass across Android, Desktop, and Web Studio.
- **TTML Word/Duet Lyrics & Streaming Waterfall**: `TtmlParser` for syllable/word-synced and duet-aligned TTML alongside new `SimpMusicLyricsProvider` and `BetterLyricsProvider` sources, offline 6-script transliteration (Bangla, Hindi, Urdu RTL, Japanese, Korean, Cyrillic), and leak-proof sequential per-word karaoke sweep.
- **10-Foot Living Cinema Mode**: Full-screen ambient stage with giant synced lyrics, auto-hiding glass HUD, and live shader backdrop on Android (`CinemaStage`), Desktop, and Web Studio.
- **4-Style Lyrics Poster PNG Studio & Zero-Cloud Sonic DNA**: High-DPI shareable lyric poster exporters (`Artwork` / `Liquid Glass`, `Colour`, `Light` / `Editorial`, `Vinyl`) and completely on-device listening archetype / circadian / loyalty `SonicDna` profiles with zero telemetry.
- **Studio Audio DSP, Speed & Ecosystem**: Predictive stream prefetch + single-flight `InstantCatalogueCache`, Mid/Side `SpatialSoundstage` with 120 Hz bass mono-lock, zero-permission 24-band PCM FFT `AudioSpectrumTap`, `SmartQueueDj` harmonic tempo flow, `FuzzySearch`, and `SitaraConnectServer` LAN remote control.

### Changed

- Upgraded Android (`versionName = "3.0.0"`, `versionCode = 30`), Desktop (`packageVersion = "3.0.0"` with bundled TLS/runtime JVM modules), and Web Studio (`sitara-studio-v4` cache) in lockstep with refreshed Star & Orbit v3 branding and Liquid Glass separation across all screens.
- Refreshed all 200+ Roborazzi visual baselines, 2x Retina Desktop SkSL renders, and Playwright WebGL2 captures.

## [1.0.0] - 2026-10-23

The rest of Phase C, and the first release candidate: every slice of the Phase C plan is in.

### Pass 3

- Downloads have a storage cap (Settings → Downloads → Storage used): 2, 5, 10 or 25 GB. Finished downloads over the cap are removed oldest first; the song playing now and unfinished or unknown-size downloads are never removed, and No cap deletes nothing. The sheet shows the space used, the cap and the song count, and remembers the choice.
- Download liked songs (Settings → Downloads, off by default): turning it on downloads every liked song that is missing, a later like downloads itself without another tap, and an unlike keeps the file. The row counts how many likes are downloaded, songs on the phone are skipped, and songs already downloaded or waiting are not asked for twice.
- Song info (any song's menu → Song info): album, source (YouTube Music or On this phone), the stream format Sitara last saw, the downloaded file's size, and how often and when you last played the song. Facts Sitara does not know are left out instead of shown as blank or zero, a song never played says so, and the sheet closes with Back. The song menu scrolls on short screens so the new row is always reachable.
- Up next can shuffle only what is still to come, leaving the current song and everything already played where they are, and remove repeated songs in one tap while the first copy stays. Each pill appears only when it would do something; the removal says how many songs went, and Undo puts the exact order and playback position back. Any queue edit in between makes that Undo do nothing instead of overwriting the newer edit.
- Synced lyrics can be shifted against the song from the Timing row in the lyrics source sheet: half a second at a time, up to five seconds either way, with the current shift shown and a Reset. The sung line and the line a tap seeks to both follow the shift, the choice is remembered across songs and restarts, and plain lyrics do not show the row because they have no timing to move.
- The sleep timer fades the last eight seconds to silence in 50 ms steps and then pauses once. The fade multiplies with a crossfade instead of fighting it, so a blend stays smooth while the timer runs down; the countdown still updates once a second, and starting, extending or cancelling restores full volume. End of song still stops at the boundary without a fade.
- Long-press the Sitara icon for Search, Liked songs and Now Playing. A shortcut opens its page even when a detail page or Now Playing is already open; Back closes the Liked songs page a shortcut opened and returns to Library. The launcher icon already carries a single-colour monochrome layer for Android 13+ themed icons; a test now checks that layer and the shortcut definitions so they keep working.

### Pass 2 fixes

- Exports validate and stage audio before replacing files, keep going after a download disappears, and explain each skipped song. Long Unicode names retain collision suffixes; lyrics come from one selected source. Completion is announced after leaving Settings.
- Playlists, imports, queue saves and backups preserve repeated songs in order. Backup format 2 reads format 1; a settings failure after library restoration is reported separately.
- KuGou requires a matching credited artist. Translation splits oversized Unicode lines into bounded requests while keeping their line structure.
- Automix waits for ready transports and a fresh whole-bar fade, settles variable seek delays without repeated intro rewinds, clears beat alignment after buffering, and uses a plain fade for incompatible tempos. Seeking, queue changes and disabling analysis cancel stale work; loudness matching includes the active audio processing.
- Startup and separate Home/Library scroll gates require complete measurements. Profiles are recorded through real UI journeys and checked in the normal minified release; thresholds are calibrated from three comparable CI runs.
- Repeated import completion is transactional; review choices survive database reopening and repeated source rows. Completed Spotify imports retain the partial-list notice, and playlist/album links can open Import directly.
- Previews offer Save and explain unavailable collections. QR image sharing survives sheet dismissal and reports errors. Share and preview actions remain reachable at 200% text; song menus expose an accessibility action and album information. Local collection labels use the selected language, and a cancelled back gesture springs back.

### Added

- Settings → Downloads → Export to a folder (also Export on Library's Downloads): downloaded songs copied to a folder you pick as files any music app or computer can play, Opus as `.opus` and AAC as `.m4a`, tagged with title, artist, album, the cover and plain lyrics, with a `.lrc` file beside each song that has synced lyrics. Exporting again replaces the files; a song not fully downloaded is skipped and counted.
- KuGou as a third lyrics source (no key), with synced lyrics for many songs LRCLIB lacks; credit lines are dropped and it ranks with the others.
- Automix (Settings → Sound): songs blend on the beat. Sitara reads the first and last half minute of each song once, finds its tempo, beats and bar lines, and keeps them on the phone. A blend starts on a bar line and lasts 16, 8 or 4 whole bars, the next song joins on an intro bar line within eight seconds, a tempo within 8 % is matched (half and double time count) and kept on the beat while both play, and the louder song is brought down. Without a clear beat it is a 6-second crossfade; songs from one album stay gapless. Now Playing shows "Automix · 124 → 128 BPM · 8 bars" during a blend.
- Import a public Spotify playlist or album by its link (pasted or shared to Sitara), without an account or key: the first 100 songs Spotify shows publicly are looked up in YouTube Music and reviewed like a file's; a longer playlist says so and points to a CSV export.
- Share a song (from its menu), an album, a playlist or an artist (from its page): a sheet with a QR code to scan from the screen, Send link, and Share QR image. Songs on the phone have no link and no Share.
- Long-press an album, playlist or artist anywhere (Home, Search, Library, artist pages) for a preview: cover and name at once, the first songs as they load, Play, Shuffle, Open and Share.
- Palettes in Appearance: seven ready-made looks (Sitara, Saffron dusk, Lotus, Indigo ink, Harbour, Monsoon, Tea garden), each an accent with a warm, cool, ink or green cast on the surfaces, all readable at 4.5:1 in light, dark and pure black.
- Predictive back on Now Playing: the stage shrinks toward the dock as you hold the back gesture, springs back if you cancel and collapses when you let go.
- Bangla: the whole app is translated. On Android 13 and later, Appearance → Language picks the phone's language, English or বাংলা, and Sitara is in the system's per-app language list. Layouts mirror in right-to-left languages.

### Changed

- Every screen's text comes from string resources; section and page titles are headings for TalkBack.
- The app carries a baseline profile, so its own code is compiled ahead of time on install.
- The database is at version 12 (automix analyses, partial-import disclosure, and stable playlist occurrence identities); existing data is kept.

### Tests and checks

- An accessibility gate over every main screen (each control named, at least 48 × 48 dp, headings present), a translation check (every string has a Bangla one with the same arguments), and screenshots in Bangla, right to left and at 200 % text.
- Device screens decodes a drum track on the emulator through the platform decoder and checks automix finds 126 BPM, captures four screens in Bangla, and gates cold start and scrolling jank on the minified build.

## [0.10.0] - 2026-10-21

Polish slice 10: your own music, local audio, backup and restore.

### Added

- Library → On this phone: the music saved on the phone and in folders you pick, as songs, albums, artists or folders, in a grid or a list and your chosen order, with Play and Shuffle. Albums open in track order.
- Access to the phone's music is asked for only when you choose Allow access (music and audio on Android 13 and later, storage before). Without it, Choose a folder still works: the system's folder picker grants Sitara that folder alone, and the grant is kept across restarts.
- Tags come from MediaStore or the file: title, artist, album, length, track number and the embedded cover. A file without tags is listed under its file name by "Unknown artist". The same song found twice (a picked folder inside the phone's music) is listed once. A rescan reads only new and changed files.
- A folder Sitara can no longer read keeps its songs and says so, with Relink folder; removing a folder forgets its songs but not your likes or playlists.
- Songs on the phone play from their files and queue, like, join playlists, count in Your stats, scrobble and find lyrics by their tags just as streamed songs do. Their menu has no Download, and radio, which needs a catalogue song, is not offered for them.
- Search lists matching songs on the phone first, with an On this phone badge, also when there is no connection.
- Settings → Library → Backup and restore: one JSON file, saved where you choose, with your liked songs, saved albums and artists, playlists in their order, every kept play, each song's volume and lyrics source, and your settings. It names its format, a schema version and the app version.
- Restoring asks first, then checks the whole file before it changes anything: a damaged or cut-off file, a file that is not a Sitara backup, or one from a newer Sitara changes nothing and says which it was. A good backup replaces the library in one step, then the settings.

### Changed

- The language picked for lyric translation is kept across restarts (and in backups) instead of only until the app closes.
- The database is at version 9 (two new tables for songs on the phone and picked folders); existing data is kept.

## [0.9.9] - 2026-10-21

Polish slice 9: lyrics II.

### Added

- Lyrics from YouTube Music as well as LRCLIB. YouTube Music's are the plain lyrics on a song's Lyrics tab, credited to whoever licensed them (Musixmatch, LyricFind). Both sources are asked at once; one that fails or gives no answer within 10 seconds is left out.
- The lyrics shown first are synced before plain, then filed under a song as long as this one (within 2 seconds), then under its exact title and artist.
- A "Source: LRCLIB, synced" chip over the lyrics opens every source's lyrics for the song: whether they are synced, how many lines, how their song's length compares, and their first lines. Picking one shows it at once and keeps it for that song. A source with nothing for the song is named.
- Translate, off until you turn it on: each line's translation appears under it, smaller and dimmer, translated by MyMemory (credited) from the language it detects into the app's language, or another you pick for the session. Translating, offline, the daily free limit, lyrics already in your language and a service error each say so, with Try again where it can help. Translations are kept on the phone per song, source and language.
- Lyric cards: Share lyrics over the lyrics, or a long press on a line, picks one to five lines; the card shows them in big heavy type with the song, the lyrics' source and Sitara's mark, over the blurred cover, in the cover's colour or on paper white, and Share image sends a 1080 × 1350 PNG through the share sheet. Nothing is saved outside the app's cache.
- Bangla, Hindi and Urdu lyrics and cards are checked in screenshots; right-to-left lines (Urdu, Arabic) start at the right edge.

### Changed

- With no lyrics found, the page names the sources it asked ("No lyrics found in LRCLIB or YouTube Music") and Try again asks them again, instead of waiting a week.
- Lyrics found earlier are kept per source; lyrics cached before this release count as LRCLIB's.

## [0.9.8] - 2026-10-21

Polish slice 8: scrobbling.

### Added

- Settings → Listening history → Scrobbling: send the songs you listen to to ListenBrainz or Last.fm. Both are off until you connect them.
- ListenBrainz: paste your user token (from listenbrainz.org/settings). Sitara checks it with ListenBrainz and shows the user it belongs to. A wrong token or no connection is explained under the field.
- Last.fm: sign in on last.fm in your browser and come back; Sitara never sees your password. This needs a Last.fm API key built into the app; a build without one says so on the page and offers no sign-in.
- A song counts once it is longer than 30 seconds and half of it, or 4 minutes, has been heard. Pauses don't count towards that, seeking back doesn't count it twice, and each loop of a song on repeat counts. The service also hears what is playing now as each song starts.
- Plays wait on the phone while you're offline or the app is closed, and go out in batches of up to 50 once there is a connection, retried with a growing wait. Each play is kept once per service and marked once that service has taken it.
- Each service shows its state (Connected, Sign in again, Paused, Not connected, Unavailable), who you're signed in as, when plays were last sent and how many are waiting, with Send now and Disconnect (which asks first and says how many waiting plays it drops). "Only songs in your library" limits a service to liked songs and songs in your playlists. Pause scrobbling stops new plays from being sent or kept for sending.
- If a service ends the sign-in (a token revoked, a session expired), plays keep waiting and the page asks you to sign in again.
- Tokens and session keys are encrypted with a key kept in the Android Keystore before they are stored.

## [0.9.7] - 2026-10-21

Polish slice 7: bring your music.

### Added

- Import playlist, from Library or Settings → Library. Paste a YouTube or YouTube Music playlist link, or pick an M3U, M3U8 or CSV file (title, artist and album columns, found by name in a header row; comma, semicolon or tab separated). Picking a file needs no storage permission. Sharing a playlist link to Sitara, or opening one, opens the import with the link filled in.
- Songs from a file are found by searching YouTube Music for their title and artist; each result is scored on the title, the artist and the length. Sure matches go straight in, songs from a YouTube link go in as they are, and uncertain ones wait in a review step: the line from your list next to the best match with its cover, and Use this, Other matches or Skip.
- While it works the import shows how many songs were found, are to check and were not found, with Cancel, which stops at once and forgets the import. An import cut short (offline, or the app closed) waits on the import screen to resume where it stopped, without adding a song twice. Importing the same link or file again updates its playlist and keeps the choices you made in review.
- Problems are worded with a way on: a link that is not a playlist link, a private or deleted playlist, no connection (with Try again), a file that can't be read or is over 4 MB. Up to 2,000 songs per import.
- Settings → Playback: stream quality on Wi-Fi and on mobile data, each Auto (High on Wi-Fi, Normal on mobile data), High, Normal (up to 96 kbps) or Data saver (the lowest offered). Changes apply from the next song; downloads always take the best stream.
- Now Playing shows the codec and bitrate the song streams in under the scrubber, for example "Opus · 160 kbps" (TalkBack reads it in words); it is hidden when unknown.

### Fixed

- The home-screen widget stayed on a loading spinner in the release build and never drew. The release build's code shrinker had removed a constructor WorkManager needs, so the background job that draws the widget never started. The widget now draws within a few seconds of being placed (Sitara with Play something, or what is playing), and the widget picker shows a true one-row picture with the play button in full instead of the two-row layout squeezed in.

## [0.9.6] - 2026-10-21

Polish slice 6: everywhere the music goes.

### Added

- Android Auto: Sitara shows up as a media app in the car. Four tabs, Recently played, Liked songs, Downloads and Library (your playlists, saved albums and saved artists), with covers as a grid and songs as a list. Search in the car finds songs, and "play … on Sitara" plays what it finds (no query plays your liked songs). Picking a song plays its list from that song. Downloads play with no connection. Like and Shuffle are on the car's player screen next to the transport. Offline, a search in the car comes back empty and an album or artist page says it can't reach YouTube Music.
- A home-screen widget, four columns by one row: cover, song and artist with previous, play/pause and next. Make it two rows tall and it adds the heart and a progress line. It takes the playing cover's colours, or your wallpaper's when wallpaper colours are on. A tap opens Now Playing. With nothing playing, Play something picks up your last queue (or opens Home when there is none).

### Changed

- When a song can't be played, the notification, lock screen, Bluetooth displays and the car now say "Couldn't play this song. Try again, skip it, or play a download." instead of a technical error, and play and skip keep working there.
- The widget redraws only when the song, play state, heart or a failure changes, and moves its progress line in 15-second steps while music plays. Nothing runs for it while paused, and nothing starts for it until a widget is placed. No new permissions.

## [0.9.5] - 2026-10-21

Polish slice 5: your stats.

### Added

- Your stats, from a tile in Library or Settings → Listening history: This week, This month, This year or All time, each starting at midnight where the phone is (a week starts on the day your language's calendar starts it).
- Stats show the time you listened and your plays, a chart of the hours you listen in (TalkBack reads the busiest hours), your top songs with plays and minutes (a tap plays them from there), your top artists with their top song's cover (a tap opens the artist) and your top albums.
- Share turns a range into a card: the top song's cover blurred behind the time you listened, your top artist and your top five songs, previewed before it goes to the share sheet as an image. No storage permission is asked for.
- Settings → Listening history: Pause listening history (new plays are not kept) and Clear listening history, which asks first. Stats say when history is paused.

### Changed

- A play is now kept once you have heard 30 seconds of a song, or half of a song shorter than a minute, with when it started and how long you listened; paused time and skipped parts don't count. Recently played and Most played follow the same rule, so a song skipped after a few seconds no longer shows up there.
- Play history keeps every play instead of the latest 500. Plays from before this version still show in Recently played and play counts, but not in stats, because they were kept without the time listened.
- Everything stays on the phone: nothing about your listening is sent anywhere.

## [0.9.4] - 2026-10-21

Polish slice 4: make it yours.

### Added

- Settings → Appearance, with a live preview card at the top that shows the page, a card, chips and a playing song in the colours you pick.
- Theme: System, Light or Dark.
- Pure black: black instead of dark grey in the dark theme, and a black Now Playing without the cover's blur. The old "AMOLED black" choice carries over to it.
- Wallpaper colours (Material You) on Android 12 and later, on by default; turn it off to use your own accent.
- Accents: Saffron, Rose, Violet, Blue, Teal or Green, each tuned for light and dark, or From artwork, which follows the cover of the song that's playing. Every accent is checked to read at 4.5:1 on every background, card and chip, in both themes, and is darkened or lightened until it does.
- Use artwork colours across the app: backgrounds, cards and chips take a tint from the playing song's cover, not only Now Playing. Text stays at 4.5:1 on them.
- The media notification and lock screen get Like (a filled heart when the song is liked), Shuffle and Repeat buttons beside play and skip, which show their state and work from there. How many of them show at once, and their colours, are up to the phone.
- Up next: swipe a song left to remove it, or use its ×; either way an Undo puts it back where it was.
- Dragging a song in Up next or in a playlist ticks the phone's haptics once for each row it passes.
- Save as playlist in Up next makes a new playlist of the playing song and everything up next, in order.
- Songs that radio adds (Start radio, or a queue running out) show under "Up next from radio". Songs you queue go ahead of them, shuffle keeps them apart, and each part reorders within itself.
- TalkBack: Remove from the queue, Move up and Move down on every Up next song; accent swatches name their colour and say which is chosen.

### Changed

- A playlist name (New playlist, Save as playlist) is saved from the keyboard's Done key or a hardware Enter too, and the keyboard closes itself.

## [0.9.3] - 2026-10-21

Polish slice 3: Search and Library that look alive.

### Added

- Search opens on your recent searches, newest first: tap one to search again, remove one with its ×, or Clear all (Sitara asks first). They are kept on the phone only, up to twenty. With none yet, Search says where they will show up and offers Start a search.
- Moods & genres from YouTube Music under them, as colour blocks in YouTube Music's own colours with black or white names, whichever reads better. A tile opens that mood's or genre's page: songs, featured and community playlists, videos and albums, drawn like Home's shelves. Tiles that lead to a page Sitara cannot show are left out.
- Suggestions while you type, from YouTube Music, as a row of pills above the filters so the results stay in view. When YouTube Music does not answer, your matching recent searches stand in.
- Search remembers the filter you used last (Songs, Albums, Artists or Playlists).
- Library pins Liked songs and Downloads at the top with how many songs each holds, then Recently played, then one kind at a time: Playlists, Songs, Albums, Artists or Downloads.
- Library as a grid of covers or a list; your choice is kept. Each kind can be ordered: Recently added and A to Z everywhere, plus Recently played and Most played for songs and artists (from your play history on the phone). Only the orders a kind can follow are offered.
- A playlist with four or more different covers shows them as a 2 × 2 collage, in Library, Add to playlist and Home's Jump back in.
- A fresh Library shows three fanned covers, what fills it, and Find music.
- Placeholders in the real layout while Library and Moods & genres load (still with Reduce motion), each announced once to TalkBack.

### Fixed

- On Now Playing, a song that cannot play no longer pushes the seek bar and the play controls below the screen on a small phone (seen on a 360 × 640 dp test phone). The cover now takes the room the controls leave, and "Couldn't play this song" with Try again and Skip is one compact row.

## [0.9.2] - 2026-10-21

Polish slice 2: a Home that fills the screen.

### Added

- Home comes from YouTube Music's own Home (signed out, for your language and country): Quick picks, playlists, new albums, songs and artists, shelf after shelf. More shelves load as you near the end of the list.
- Mood chips at the top (Relax, Workout, Focus, Commute and the others YouTube Music offers) filter Home; tap the chosen one again for all of Home. A mood whose shelves Sitara cannot play (Podcasts) says so instead of showing an empty page.
- Quick picks page four songs at a time, with the next page peeking in; tap to play, long-press or the row's button for the song's menu. Albums, playlists and songs ride carousels of 150 dp covers with two-line titles, and artists show as round portraits. A shelf has More when it leads to a playlist or an artist page.
- Listen again (your recent plays), Your likes and Jump back in follow the first shelf.
- While Home loads, placeholders in its own layout pulse gently (they hold still with Reduce motion) and TalkBack hears "Loading Home" once.
- When YouTube Music does not answer, a card says so with Try again; the trending chart and your own shelves stay below it, so Home is never blank. A shelf page that fails to load more says so with its own Try again.

### Changed

- "Recently played" on Home is now "Listen again", and "From your likes" is "Your likes". Songs on Home's shelves open their menu on a long press.
- The trending chart now only stands in when YouTube Music's Home does not load.

### Not shown

- Podcasts, mood and genre buttons and the taste-builder shelf are left out of Home, since Sitara cannot play or open them yet.

## [0.9.1] - 2026-10-21

Polish slice 1: the stage and the shell.

### Added

- Now Playing and Lyrics sit on the song's cover, blurred across the whole screen (Android 12 and later; a stretched low-resolution copy on older phones), washed in its colour with a soft glow in its accent. How dark the stage gets depends on the cover: a dark cover keeps its colour, a white one gets enough shade that every line of text stays at 4.5:1 contrast or better.
- The dock folds while you scroll on: the tabs give way to just the open one, beside the song, in a single row. Scrolling back or tapping that tab brings the tabs back. Pages keep their place either way.

### Changed

- The accent of Now Playing, the mini player and the open tab comes from the cover's most vibrant colour (its muted one when nothing in it is vibrant), and the stage's wash from its main colour, crossfading when the song changes.
- The mini player and the tabs are one floating glass pill, tinted with the cover's accent, with an accent progress line under the song.
- Lyrics are larger and heavier (32 sp extra bold). The line being sung is white; the others are dimmed and softened the further they are from it. The lyrics header shows the cover, title and artist with round Like and More buttons.
- The seek bar is thicker and grows under the finger; when a song cannot play it stays in place, still, above Try again and Skip. Shuffle and repeat are round glass buttons, and the title is set extra bold over a medium-weight artist line.
- Equaliser faders are slimmer, with a round thumb, and fill from the 0 dB line (up for a boost, down for a cut), so a flat equaliser shows nothing lit. The faders dim while the equaliser is off.
- Glass blur stays on with Reduce motion, since it does not move.

## [0.9.0] - 2026-10-20

Phase C, slice 3: sound II.

### Added

- A 10-band equaliser (31 Hz to 16 kHz, ±12 dB per band, preamp ±12 dB) built into the player, with ten presets (Flat, Bass boost, Treble boost, Vocal, Rock, Pop, Classical, Electronic, Acoustic, Late night) and your own bands. It applies while you listen, gliding to new settings without clicks, and a limiter keeps boosts from clipping. Each preset lowers the preamp by its largest boost, so it adds no level. Open it from Settings → Sound → Equaliser or from Now Playing → More.
- Use phone equaliser: on phones with an equaliser of their own (Wavelet, a vendor's sound settings), Sitara can hand its sound to it instead. Sitara's bands turn off while it is on; the option is not shown on phones without one.
- Volume for this song: a trim from −6 to +6 dB for a song mastered louder or quieter than the rest, kept with the song and applied every time it plays. Set it from Now Playing → More.

### Changed

- Now Playing's Add to playlist moved into the new More menu, next to the equaliser and the song's volume.

## [0.8.3] - 2026-10-20

### Fixed

- No grey bar is left over the bottom of the dock after you search (seen on Android 14). Sending a search, from the keyboard's search key or a hardware Enter, now closes the keyboard; before, part of it could stay open as a grey band under the dock. 0.8.1 and 0.8.2 did not fix it.

## [0.8.2] - 2026-10-20

### Changed

- The fade under the dock is a plain gradient instead of a blur.

## [0.8.1] - 2026-10-20

### Fixed

- Lyrics load for songs from channels named like "ArtistVEVO": the channel name is split back into the artist's name ("OliviaRodrigoVEVO" becomes "Olivia Rodrigo"), and a busy or failing lyrics server on one search no longer stops the others from being tried.

## [0.8.0] - 2026-10-20

Phase C, slice 2: sound I.

### Added

- Gapless playback: while a song plays, the stream of the song that follows it in the queue (after shuffle, edits and repeat) is looked up ahead, so the player has it ready and songs join without inserted silence. A skip to that song starts at once. Downloaded songs need no lookup.
- Playback speed from 0.5× to 2× and pitch from −6 to +6 semitones, set independently in a sheet from the speed button in Now Playing, with presets and Reset. They last until playback stops. Lyrics keep time at any speed.
- Skip silence in Settings → Sound, off by default.
- Sleep timer: any number of minutes up to 3 hours besides the presets, and +5 or +15 minutes while it counts.

### Changed

- The sleep timer button opens a sheet (presets, custom minutes, end of this song, time left, extend and Turn off) instead of cycling through 15 min, 30 min and end of track. It takes the accent colour while a timer is set.

### Fixed

- When YouTube refuses a song's stream to NewPipe, Sitara asks two other YouTube clients (visionOS, then iOS) before it gives up, and asks the one that worked first for that song afterwards. This does not get past a "confirm you're not a bot" check on your network.
- A song that cannot be played says so instead of sitting at 0:00 behind a Play button: Now Playing shows "Couldn't play this song" with Try again and Skip in place of the scrubber, and the mini player swaps Play for the same two buttons. Nothing is skipped without you choosing to.
- Lyrics are found for more music videos: featured artists ("(feat. X)", "ft. X") are left out of the lyric search, "Artist - Topic" channels count as the artist, and the title as uploaded is tried when the cleaned-up one finds nothing.

## [0.7.0] - 2026-10-20

Phase C, slice 1: real artwork and a player that looks like the music.

### Added

- Real covers everywhere in the app: songs, albums, artists and playlists on Home, Search, the Library, artist, album and playlist pages, Up next, the mini player and Now Playing. Each cover is fetched in a size that fits where it is drawn and kept in memory and on disk. YouTube video thumbnails are cropped to the square of their picture, without the black bars.
- Now Playing takes its colours from the cover: the backdrop, the glow behind the sleeve, the scrubber, shuffle, repeat and like, and the mini player's tint. The highlight colour is checked to stay readable (at least 4.5:1) on the backdrop. Colours fade from song to song, or change at once with reduced motion. The AMOLED theme keeps saffron.
- Lyrics: scrolling them by hand stops the list from following the song, and a "Back to current line" button returns to it. Tapping a line still jumps there.

### Changed

- While a cover loads, or when it cannot (offline, removed, no image), the generated gradient cover shows instead, and the player keeps colours from the song's own palette.

### Fixed

- The device screenshot job waits longer on a slow emulator and dismisses a system "isn't responding" dialog instead of failing.

## [0.6.0] - 2026-10-20

Phase B, slice 5: offline listening and sound. This completes Phase B.

### Added

- Downloads: Download a song from its menu, or a whole album or playlist (yours, liked songs, or one from YouTube Music) with Download all. Downloaded songs play with no connection; songs that are not downloaded stream as before. A downloaded badge marks them on album and playlist pages.
- A Downloads section at the end of the Library lists every download with its progress, "Waiting for Wi-Fi" or "Failed", and lets you cancel, delete, retry, or play the downloads in order. Downloads carry on in the background with a progress notification after the app is closed.
- Settings, Downloads: "Download on Wi-Fi only" (on by default), storage used, and Remove all downloads (it asks first).
- Normalise loudness (on by default): songs play at a similar volume. YouTube's own loudness values are not available through NewPipeExtractor, so Sitara levels the sound gently as it plays: at most 6 dB louder, never past −1 dBFS peaks, never in sudden jumps. Off leaves the sound untouched.
- Crossfade (Off, or 1 to 12 seconds): the end of a song overlaps the start of the next. Songs from the same album, a song on repeat, and the song an end-of-song sleep timer stops after still play without a gap. Pausing, seeking, skipping or a phone call ends a fade at once.

### Changed

- Settings gain Sound and Downloads groups.

## [0.5.0] - 2026-10-20

Phase B, slice 4: a real Home, playback that survives restarts, and lyrics.

### Added

- Home shows the songs trending now on YouTube Charts for your country (the United Kingdom's chart where YouTube has none), with loading, error and Try again states, then Recently played, Jump back in (your playlists and saved albums) and From your likes (liked songs you have not played lately). A fresh install says how Home fills up.
- Lyrics from LRCLIB: synced lyrics highlight and follow the current line and seek on tap; plain lyrics show when nothing is synced; otherwise "No lyrics found". A failed lookup offers Try again. Lyrics are cached on the device (songs with none are asked again after a week), and the page credits LRCLIB. Requests name only the app and its repository.
- The queue, the current song and the position are saved as you listen and come back, paused, after the app is closed or killed. A headset or Bluetooth play button, or Android's resume card, resumes them even when the app is not running.
- The notification, lock screen and Bluetooth displays show the song's cover.

### Changed

- The built-in sample catalogue is gone from the app: Home's sample shelves and mood pills, the sample note and Search's sample browse are removed, and release builds no longer contain sample music. Songs from the sample catalogue saved in an earlier version can no longer play.
- The database moves to version 2 (new tables for the play queue and the lyrics cache; existing data is kept).

## [0.4.0] - 2026-10-20

Phase B, slice 3: your own library, stored on the device.

### Added

- Like songs from the player or from any song's menu (the ⋮ button, or a long press on the row). Liked songs have their own page with Play all and Shuffle.
- Save albums and artists from their pages.
- Playlists of your own: create one from the Library or inline while adding a song, then rename it, delete it, reorder songs by dragging (or with TalkBack's Move up and Move down) and remove songs.
- Add to playlist from any song's menu and from the player.
- Play next and Add to queue from any song's menu. Up next can be reordered by dragging, and songs removed from it.
- Recently played: songs are recorded when they actually start playing (the latest 500 plays are kept).
- The Library tab now shows only what you saved: Liked songs, Playlists, Recently played, Albums and Artists, each with its own empty state.

### Changed

- The library is stored on the device with Room. The database schema is exported and committed, and CI fails if it changes without being committed.
- Search's sample browse no longer lists sample liked songs.

## [0.3.0] - 2026-10-20

Phase B, slice 2: real detail pages.

### Added

- Artist pages from YouTube Music: name, top songs (the artist's own songs, as YouTube Music song search ranks them) and an albums-and-singles shelf from the channel's Releases tab.
- Album and playlist pages from YouTube Music, with the full track list and durations; long playlists load up to 500 songs.
- Search filters: Songs, Albums, Artists and Playlists. Each result opens its page.
- Play all and Shuffle on albums, playlists and artist top songs; tapping a song plays from that song.
- Tap an album's artist, or the artist in Now Playing, to open the artist.
- Start radio on the Up next page, and a queue about to run out carries on with related songs (songs only, nothing already queued).
- Detail pages show loading, error with "Try again", and empty states; Back returns page by page, and the pages survive the app being closed in the background.

### Changed

- Sample albums, artists and playlists open the same pages as real ones.
- YouTube Music gives no release year, so real albums show "Album" without one.

## [0.2.0] - 2026-10-20

Phase B, first release: real music from YouTube Music.

### Added

- Live song search on YouTube Music through NewPipeExtractor v0.26.5 (new `:source:youtube` module, OkHttp downloader).
- Search results play through the existing player and queue together; the best audio-only stream (opus or m4a, https) is picked per song.
- Search shows loading, empty and error states, with a "Try again" action.
- Paste a YouTube Music, YouTube or youtu.be link into Search to get that song, ready to play.
- Open or share those links into Sitara: the song starts playing. Shared plain text becomes a search. Tapping a link needs Sitara allowed under Android's "Open by default"; sharing always works.

### Changed

- Home and Library say that they show built-in sample music; search suggestions are now genre searches.
- Sample lyrics appear only on sample songs, never on real ones.
- Search says "1 result" instead of "1 results".

## [0.1.0] - 2026-10-18

Phase A: foundation, plus the first UI redesign.

### Changed

- Redesigned Home screen.
- Library with grid and list views, plus new album and artist pages.
- Redesigned Search and Settings screens.
- Slimmer scrubber in the full player.
- README with the split-star logo and current device screenshots.

### Fixed

- Play/Pause now responds correctly after seeking within a track.
- Shuffle no longer fails on an empty queue lookup.
- Track completion is synchronised with the player, and the stream loader keeps its state across reloads.

### Added

- Multi-module project: `:app`, `:core:model`, `:core:common`, `:core:data`, `:core:player`, `:core:designsystem`, `:source:api`, `:source:fake`, `:source:lyrics` and feature modules for home, search, library, player and settings.
- App shell with a floating glass pill tab bar (Haze blur on Android 12+, tinted scrim fallback on older versions).
- Home, Search and Library screens on a built-in sample source with generated gradient covers.
- Mini player docked above the tab bar: swipe up to open, swipe down to hide, swipe sideways to skip.
- Full player sheet on a single critically damped spring with drag-velocity hand-off.
- Artwork-tinted gradient backdrop, scrubber, and an Up next / Lyrics pager.
- Word-level karaoke lyrics, backed by an LRC and enhanced word-timed LRC parser.
- Queue engine with shuffle that restores the original order, and repeat off / all / one.
- Crossfade curve math and LUFS normalisation gain towards a −14 LUFS target.
- Sleep timer by minutes or at the end of the current track.
- Artwork palette to theme mapping with contrast-checked colour roles.
- Settings stored in DataStore: theme (dynamic, artwork or AMOLED black) and reduced motion.
- Demo playback of a royalty-free stream through a Media3 `MediaSessionService`.
- `SitaraMotion` design tokens: snappy, smooth and gentle springs plus 120, 220 and 360 ms fades.
- Unit tests (JUnit, Turbine, MockK) and Roborazzi screenshot tests on Robolectric.
- GitHub Actions workflows: CI (ktlint, unit tests, screenshot tests, debug APK artifact), release on `v*` tags with SHA256SUMS, GitHub Pages site, gitleaks scanning and a manual screenshot refresh workflow.
- Project documentation: README, architecture and design system guides, contributing guide, code of conduct, security policy and the project website.

[Unreleased]: https://github.com/muhib-karim/sitara/compare/v3.0.0...HEAD
[3.0.0]: https://github.com/muhib-karim/sitara/compare/v1.0.0...v3.0.0
[1.0.0]: https://github.com/muhib-karim/sitara/compare/v0.10.0...v1.0.0
[0.10.0]: https://github.com/muhib-karim/sitara/compare/v0.9.9...v0.10.0
[0.9.9]: https://github.com/muhib-karim/sitara/compare/v0.9.8...v0.9.9
[0.9.8]: https://github.com/muhib-karim/sitara/compare/v0.9.7...v0.9.8
[0.9.7]: https://github.com/muhib-karim/sitara/compare/v0.9.6...v0.9.7
[0.9.6]: https://github.com/muhib-karim/sitara/compare/v0.9.5...v0.9.6
[0.9.5]: https://github.com/muhib-karim/sitara/compare/v0.9.4...v0.9.5
[0.9.4]: https://github.com/muhib-karim/sitara/compare/v0.9.3...v0.9.4
[0.9.3]: https://github.com/muhib-karim/sitara/compare/v0.9.2...v0.9.3
[0.9.2]: https://github.com/muhib-karim/sitara/compare/v0.9.1...v0.9.2
[0.9.1]: https://github.com/muhib-karim/sitara/compare/v0.9.0...v0.9.1
[0.9.0]: https://github.com/muhib-karim/sitara/compare/v0.8.3...v0.9.0
[0.8.3]: https://github.com/muhib-karim/sitara/compare/v0.8.2...v0.8.3
[0.8.2]: https://github.com/muhib-karim/sitara/compare/v0.8.1...v0.8.2
[0.8.1]: https://github.com/muhib-karim/sitara/compare/v0.8.0...v0.8.1
[0.8.0]: https://github.com/muhib-karim/sitara/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/muhib-karim/sitara/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/muhib-karim/sitara/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/muhib-karim/sitara/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/muhib-karim/sitara/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/muhib-karim/sitara/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/muhib-karim/sitara/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/muhib-karim/sitara/releases/tag/v0.1.0
