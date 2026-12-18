<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/brand/banner-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/brand/banner-light.png">
  <img src="docs/assets/brand/banner.png" alt="Sitara v7.0.0: Reference sound across eight platforms" width="100%">
</picture>

<!-- vet-brand-kit:start -->
<p align="center">
  <img src="docs/assets/brand/logo.svg" alt="Sitara v7.0.0 Carbon Studio split-orbital mark" width="76" height="76">
</p>

<p align="center">
  <a href="https://muhib-karim.github.io/sitara/"><img src="docs/assets/brand/btn-site.svg" alt="Live Showcase"></a>
  <a href="https://muhib-karim.github.io/sitara/studio/"><img src="docs/assets/brand/btn-studio.svg" alt="Launch Web Studio"></a>
  <a href="#install"><img src="docs/assets/brand/btn-quickstart.svg" alt="Install v7.0"></a>
  <a href="#features"><img src="docs/assets/brand/btn-features.svg" alt="Features"></a>
</p>
<!-- vet-brand-kit:end -->

[![CI](https://img.shields.io/github/actions/workflow/status/muhib-karim/sitara/ci.yml?branch=main&label=CI&logo=githubactions&logoColor=white&style=flat-square)](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml)
[![End-User UX](https://img.shields.io/github/actions/workflow/status/muhib-karim/sitara/end-user-agents.yml?branch=main&label=UX%20Agents&logo=githubactions&logoColor=white&style=flat-square)](https://github.com/muhib-karim/sitara/actions/workflows/end-user-agents.yml)
[![Release](https://img.shields.io/github/v/release/muhib-karim/sitara?style=flat-square&color=F6CA70)](https://github.com/muhib-karim/sitara/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-F6CA70?style=flat-square)](LICENSE)
[![8 Platforms](https://img.shields.io/badge/platforms-iOS%20%C2%B7%20Android%20%C2%B7%20TV%20%C2%B7%20Desktop%20%C2%B7%20Web-0E0F12?style=flat-square)](https://muhib-karim.github.io/sitara/)
[![Swift 5.9 + Metal](https://img.shields.io/badge/Swift-iOS%2017%2B%20%C2%B7%20Metal-F05138?style=flat-square&logo=swift&logoColor=white)](ios/)
[![Kotlin 2.4 + Compose](https://img.shields.io/badge/Kotlin-Android%20%C2%B7%20TV%20%C2%B7%20Desktop-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](app/)
[![Rust C-ABI / JNI / WASM](https://img.shields.io/badge/Rust-C--ABI%20%C2%B7%20JNI%20%C2%B7%20WASM-DEA584?style=flat-square&logo=rust&logoColor=white)](rust/sitara-core)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-Support-FFDD00?style=flat-square&logo=buymeacoffee&logoColor=071222&labelColor=0B192E)](https://buymeacoffee.com/muhib.karim)

**An open-source, eight-surface music studio for Native iOS & iPadOS, Android Phone/Tablet/Auto, Android TV Leanback, Desktop (macOS, Windows, Linux + Big-Picture TV Mode), WebGL2 Web Studio PWA, and Smart TV Web (`site/tv/`) — unified in Carbon Studio & Archival Gallery Paper (`DESIGN.md`) and powered by `rust/sitara-core` across C-ABI, JNI, and Binaryen v134 SIMD128 WASM.**

[Homepage](https://muhib-karim.github.io/sitara/) ·
[Web Studio PWA](https://muhib-karim.github.io/sitara/studio/) ·
[Smart TV Web App](https://muhib-karim.github.io/sitara/tv/) ·
[AltStore iOS Source](https://muhib-karim.github.io/sitara/altstore.json) ·
[v7.0.0 Report](docs/reports/REPORT_v700.md) ·
[Releases](https://github.com/muhib-karim/sitara/releases) ·
[Architecture](docs/ARCHITECTURE.md) ·
[Design System](DESIGN.md) ·
[Changelog](CHANGELOG.md) ·
[Support Sitara](https://buymeacoffee.com/muhib.karim)

</div>

---

<!-- vet-poster:start -->
<p align="center">
  <img src="docs/assets/brand/poster.png" alt="Sitara v7.0.0 Eight-Surface Architecture Poster" width="100%">
</p>
<!-- vet-poster:end -->

## Eight surfaces, one acoustic core

| Surface | Stack | Highlights |
| --- | --- | --- |
| **Native iOS & iPadOS** *(iPhone & iPad)* | Swift 5.9 · SwiftUI · Metal `AtmosphereShader` · `AVAudioEngine` · `SitaraCore.xcframework` | Native iOS 17+ flagship (`app.sitara.music`, **5,479** Swift+Metal LOC after `−48.8%` Ponytail refactor) with zero-alloc 15 Hz CoreAudio FFT/Camelot tap, `SitaraCoreFFI` C-ABI static XCFramework (`aarch64-apple-ios` + simulator), iPhone floating dock & iPad `NavigationSplitView`, 10-band EQ + AutoEQ, Bauer Crossfeed, Sitara Sing, SponsorBlock, 4-style `ImageRenderer` Poster Studio, Backup v2 JSON, and AltStore/SideStore source. |
| **Android Phone · Tablet · Auto · Widget** | Kotlin 2.4 · Jetpack Compose · Media3 1.10 · 16KB-aligned JNI · AGSL | **Carbon Studio** dark (`#0E0F12`) & **Archival Gallery Paper** light (`#FBF9F5`) with Starlight Gold (`#F6CA70`) accents, API 33+ AGSL shaders, adaptive tablet navigation rail + shelf spacing, USB DAC/Wired/LDAC route telemetry, **AutoEQ**, **SponsorBlock**, **Camelot DJ**, **A–B Practice Loop**, Signal Path + Pure Bypass, Poster Studio, Sonic DNA, Android Auto, Glance widget, full EN & বাংলা UI. |
| **Android TV Leanback** | Compose UI · `SitaraTvActivity` & `SitaraTvShell` | Native `1920x1080` D-Pad spatial focus engine (`SitaraTvShell` slimmed `−55.2%` to 976 LOC with Roborazzi parity preserved), featured hero stage, crisp carousels, Search/Library/Connect rail views, and living-room 10-foot Cinema Lyrics stage. |
| **Desktop & Big-Picture TV Mode** *(macOS · Windows · Linux)* | Compose Multiplatform (`:desktop`) · Skiko SkSL · Rust JNI · `mpv` IPC | Native 3-pane Carbon Studio workstation (`5,230` Kotlin LOC, `DesktopTvMode` 10-foot UI, `DesktopTheme` unified hairlines), `mpv` JSON-IPC (Unix socket + Windows named pipe) with fallback, **10/10** Desktop UX journeys passing with `0` findings (`JNI = Rust Native SIMD`), **AutoEQ**, **Discord Rich Presence**, **SponsorBlock**, Signal Path + Pure Bypass, pure-Skia Poster & Taste DNA exporter. |
| **Homepage, WebGL2 Studio PWA & Smart TV Web** | WebGL2 `#version 300 es` · `317 KB` Binaryen 134 WASM · Web Audio API | Carbon Studio Homepage (`site/`, **−37.5%** audited code bloat eliminated), zero-install PWA (`site/studio/`, `sitara-studio-v11`) with visibility/reduced-motion loop pausing, DOM-aligned EQ curve, `WasmLibraryIndex`, `WasmStudioDspChain`, **SponsorBlock** scrubber ticks, BroadcastChannel Jam, Poster Studio, plus **`site/tv/`** (`1920x1080` D-Pad & Gamepad TV Web App). |

---

## Performance, Optimization & Code Discipline

**Sitara v7.0.0** combines **Fast Anything** (const lookup tables, zero-copy `&[u8]` parsers, flat CSR trigram index arrays, stack buckets, sparse EQ bitmasks, and Binaryen v134 `-O4 --enable-simd` WASM) with **Ponytail** senior-minimalist refactoring (deleting duplicated slabs, idle render loops, and redundant wrappers across Swift, Kotlin, Rust, and JS):

<p align="center">
  <img src="docs/assets/brand/benchmarks.png" alt="Sitara v7.0.0 Measured Colab Speedups and Ponytail Code Discipline" width="100%">
</p>

| Cloud Benchmark (`sitara-fast-anything` · Colab Xeon 2.2 GHz) | Before / Baseline | Sitara v7.0.0 (`wasm-node` / Binaryen 134) | Result |
| --- | --- | --- | --- |
| **10,000-Track Fuzzy Library Search** (`CSR` 3-gram WASM) | `42,428.43 µs` *(pure JS linear)* | **`5.89 µs/op`** *(v6 WASM `6.72 µs`)* | **`7,203.55×` faster** |
| **100,000-Track Library Index Search** (`CSR` 3-gram WASM) | `19,526.85 µs` *(linear scan)* | **`6.44 µs/op`** *(v6 WASM `7.50 µs`)* | **`3,030.61×` faster** |
| **48×48 OKLCH Palette Extraction** (`const LUT` + `1-NR cbrt`) | `1,283.83 µs` *(JS)* · `122.13 µs` *(v6 WASM)* | **`36.81 µs/op`** *(native unit test `<100 µs` PASS)* | **`34.9×` vs JS · `3.32×` vs v6** |
| **TTML 200-Line Syllable Parse** (zero-copy byte scan) | `1,232.89 µs` *(v6 WASM)* · `1,025.40 µs` *(JS)* | **`682.58 µs/op`** | **`1.81×` vs v6 WASM** |
| **LRC 400-Line Timed Parse** (byte-slice scanner) | `1,167.09 µs` *(legacy JS)* | **`968.31 µs/op`** | **`1.21×` faster** |
| **32×256-pt Radix-2 FFT + LUFS + Beat Flux** | `1,309.25 µs` *(JS)* | **`659.88 µs/op`** | **`1.98×` vs JS** |
| **Lyrics Active-Line Lookup** (`O(log N)` binary search) | `1.21 µs` *(O(N) scan)* | **`0.24 µs` (JS) · `0.45 µs` (WASM)** | **`5.15×` / `2.69×` faster** |
| **Bangla 6-Script Transliteration** (ASCII fast-path) | — | **`6.28 µs/line`** | Zero-alloc ASCII path |
| **Binaryen v134 WASM Size** (`-O4 --enable-simd`) | `362,071 B` *(unoptimized wasm-bindgen)* | **`317,250 B`** *(`310 KiB`)* | **`−12.4%` binary size** |

| Surface Layer (Ponytail Refactor Audit) | Before | After v7.0.0 | Reduction |
| --- | ---: | ---: | ---: |
| **Native iOS & iPadOS** (`19` Swift files in `ios/Sitara/`) | `10,567` LOC | **`5,407` LOC** *(+ `72` Metal + `859` tests)* | **`−48.8%`** |
| **Desktop, Android TV & Player** (`18` Kotlin files) | `11,334` LOC | **`7,756` LOC** *(`Desktop −30.7%` · `SitaraTvShell −55.2%`)* | **`−31.6%`** |
| **Rust Core Modules** (`8` `src/*.rs` modules) | `6,355` LOC | **`4,480` LOC** *(`translit −48.4%` · `dsp −47.7%`)* | **`−29.5%`** |
| **Web Studio & Smart TV JS** (`4` core JS modules) | `2,123` LOC | **`1,344` LOC** *(`tv.js −63.3%` · `poster.js −44.8%`)* | **`−36.7%`** |
| **Total Audited Surface Code** | **`30,379` LOC** | **`18,987` LOC** | **`−37.5%`** |

### Competitive Matrix

| Capability | Sitara v7.0.0 | BitChord | Metrolist | Meld | Spotify / Apple / Tidal |
| --- | :---: | :---: | :---: | :---: | :---: |
| **Platform & TV Reach** | **iOS & iPadOS · Android · Tablet · Auto · Android TV · Desktop (macOS/Win/Linux + TV) · WebGL2 PWA · Smart TV** | Android · Android TV *(GPL-3.0)* | Android · iOS · Desktop *(GPL-3.0)* | Android · iOS · Desktop *(GPL-3.0)* | Closed native & TV apps *(no open PWA)* |
| **DSP Transparency & Pure Bypass** | **Signal Path + −14 LUFS + 1-tap Pure Direct** | ~ | — | — | Opaque / OS dependent |
| **AutoEQ + 10-Band + Crossfeed + Sing** | **All 4 built-in** *(LR4 190 Hz + Bauer bs2b)* | 10-band EQ only | System EQ | Custom EQ | Fixed presets / closed codecs |
| **SponsorBlock Audio Segment Skip** | **Y** *(SHA-256 privacy prefix + scrubber markers)* | ~ | ~ | ~ | — |
| **Offline 6-Script Karaoke & TTML** | **বাংলা · हिन्दी · اردو RTL · 日本語 · 한국어 · Кириллица** | ~ | Partial | — | Closed / account-locked |
| **Harmonic Camelot DJ & A–B Loop** | **Goertzel 1A–12B + BPM + A–B bounds** | — | — | — | — *(cloud-only mix)* |
| **Zero-Cloud Library, Stats & Taste DNA** | **Schema v2 JSON + Local files + `.opus`/`.m4a` export** | Backup only | Backup only | Backup only | Cloud lock-in & telemetry |

---

## Screenshots

<div align="center">

### Native iOS & iPadOS (iPhone 16 Pro Max · SwiftUI + Metal)

| Home *(Carbon Dark)* | Now Playing & SponsorBlock | Signal Path *(Pure Direct)* | Bangla Lyrics *(Rust Translit)* | Urdu RTL Lyrics | Settings *(Archival Light)* |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/ios_home_dark.png" alt="Sitara v7.0.0 iOS Home in Carbon Dark" width="140"> | <img src="docs/screenshots/ios_player_dark.png" alt="Sitara v7.0.0 iOS Now Playing with Signal Path and SponsorBlock" width="140"> | <img src="docs/screenshots/ios_signal_path_dark.png" alt="Sitara v7.0.0 iOS 5-node Signal Path Pure Direct sheet" width="140"> | <img src="docs/screenshots/ios_lyrics_bn_dark.png" alt="Sitara v7.0.0 iOS Bangla karaoke lyrics with offline Rust transliteration" width="140"> | <img src="docs/screenshots/ios_lyrics_ur_rtl_dark.png" alt="Sitara v7.0.0 iOS Urdu RTL karaoke lyrics" width="140"> | <img src="docs/screenshots/ios_settings_light.png" alt="Sitara v7.0.0 iOS Settings in Archival Gallery Paper light mode" width="140"> |

### Living Room TV & Adaptive Large Screens

| Android TV Leanback Home | Android TV Cinema Lyrics | Desktop Big-Picture TV Mode | Smart TV 10-Foot Web App | Tablet Adaptive Home |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/tv_home_dark.png" alt="Sitara Android TV Leanback home with hero stage" width="180"> | <img src="docs/screenshots/tv_cinema_dark.png" alt="Sitara Android TV 10-foot Cinema Lyrics stage" width="180"> | <img src="docs/screenshots/desktop_tv_bigpicture.png" alt="Sitara v7.0.0 Desktop Big-Picture TV mode" width="180"> | <img src="docs/screenshots/tv_web_home_1080p.png" alt="Sitara v7.0.0 Smart TV 10-foot Web App (site/tv)" width="180"> | <img src="docs/screenshots/tablet_home_dark.png" alt="Sitara adaptive Android Tablet layout" width="180"> |

### Desktop (macOS · Windows · Linux) & WebGL2 Web Studio PWA

| Desktop Carbon Studio Stage | Desktop 10-Foot Cinema Lyrics | Desktop AutoEQ & 10-Band Equalizer |
| :---: | :---: | :---: |
| <img src="docs/screenshots/desktop_home_stage.png" alt="Sitara v7.0.0 Desktop 3-pane Carbon Studio workstation" width="280"> | <img src="docs/screenshots/desktop_cinema_lyrics.png" alt="Sitara v7.0.0 Desktop Cinema lyrics mode with Starlight Gold rail" width="280"> | <img src="docs/screenshots/desktop_equalizer.png" alt="Sitara v7.0.0 Desktop Equalizer with AutoEQ targets and response curve" width="280"> |

| WebGL2 Studio PWA *(Carbon Dark)* | WebGL2 Studio *(Archival Paper Light)* | Web Studio 10-Foot Cinema Mode |
| :---: | :---: | :---: |
| <img src="docs/screenshots/web_studio_desktop.png" alt="Sitara v7.0.0 Web Studio PWA in Carbon Dark" width="280"> | <img src="docs/screenshots/web_studio_light.png" alt="Sitara v7.0.0 Web Studio PWA in Archival Gallery Paper light mode" width="280"> | <img src="docs/screenshots/web_studio_cinema.png" alt="Sitara v7.0.0 Web Studio 10-foot Cinema Mode" width="280"> |

### Android (Phone · Auto · Widget)

| Home | Player | Signal Path | Lyrics | Vinyl Poster | Stats & Sonic DNA | Equalizer |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_dark.png" alt="Home in Carbon Dark" width="140"> | <img src="docs/screenshots/player_dark.png" alt="Now Playing on AGSL mesh with Signal Path pill" width="140"> | <img src="docs/screenshots/audio_pipeline_dark.png" alt="5-Node Audiophile Signal Path sheet" width="140"> | <img src="docs/screenshots/lyrics_dark.png" alt="Synced lyrics stage with word sweep" width="140"> | <img src="docs/screenshots/lyric_card_vinyl_dark.png" alt="Vinyl style Lyrics Poster card" width="140"> | <img src="docs/screenshots/stats_dark.png" alt="Stats with Zero-Cloud Sonic DNA" width="140"> | <img src="docs/screenshots/equaliser_dark.png" alt="Equalizer with AutoEQ profiles" width="140"> |

<sub>Verified on Colab cloud compute (`cargo test` 17/17 + wasm 18/18, `bench_parity.mjs` `PARITY_OK`, OpenJDK 21 `SitaraNativeCore` JNI probe, `ktlint 1.8.0` 0 errors, `:core:common:test`, `:core:designsystem:testDebugUnitTest`, `:feature:player:testDebugUnitTest`, `:desktop:test`, `7/7` Desktop `2880x1800` HiDPI renders, `:desktop:runDesktopUxAgent` `10/10 journeys · 0 findings`, Playwright Chromium `0 console/page/HTTP errors · 0px overflow · wasm-web`) plus GitHub Actions macOS/Linux/Windows CI & UX gates. Native iPhone 16 Pro Max captures verified directly from GitHub Actions macos-15 SitaraUxAgentUITests. Full breakdown in [REPORT_v700.md](docs/reports/REPORT_v700.md).</sub>

</div>

---

## Architecture

Shared pure-Kotlin domain/source modules (`:core:*`, `:source:*`) and `rust/sitara-core` (C-ABI, JNI, SIMD128 WASM) power **iOS & iPadOS** (`ios/`), **Android Phone/Tablet/TV** (`:app`), **Desktop & Big-Picture TV** (`:desktop`), **Web Studio PWA** (`site/studio/`), and **Smart TV Web** (`site/tv/`).

```mermaid
graph TD
    ios["ios/Sitara (Swift 5.9 · Metal · AVAudioEngine)"]
    app[":app (Android Phone · Tablet · Auto · Android TV Leanback)"]
    desktop[":desktop (macOS · Windows · Linux · Big-Picture TV)"]
    web["site/studio & site/tv (WebGL2 PWA · 10-Foot Smart TV Web)"]
    rust["rust/sitara-core (C-ABI XCFramework · JNI · 317KB SIMD128 WASM)"]

    subgraph Features
        home[":feature:home"]
        search[":feature:search"]
        library[":feature:library"]
        player[":feature:player"]
        settings[":feature:settings"]
    end

    subgraph Core
        designsystem[":core:designsystem"]
        coreplayer[":core:player (Media3 · DSP · Automix · Connect v2)"]
        data[":core:data (Room · DataStore · Imports · Export)"]
        common[":core:common (SitaraNativeCore · FuzzySearch · InstantCache)"]
        model[":core:model (AutoEQ · SponsorBlock · SignalPath · SonicDna)"]
    end

    subgraph Sources
        api[":source:api"]
        youtube[":source:youtube (+ SponsorBlock)"]
        lyrics[":source:lyrics (TTML · LRCLIB · SimpMusic · BetterLyrics · KuGou · Transliterator)"]
        scrobble[":source:scrobble"]
        spotify[":source:spotify (Playlist · Album · Track)"]
        fake[":source:fake"]
    end

    ios -.->|C-ABI| rust
    app --> home & search & library & player & settings
    app --> coreplayer & data & youtube & lyrics & scrobble & spotify & common
    desktop --> model & common & api & youtube & lyrics & scrobble & spotify & fake
    desktop -.->|JNI| rust
    coreplayer -.->|JNI| rust
    web --> rust
    home & search & library & player & settings --> designsystem & model
    player --> lyrics
    coreplayer --> api & model
    youtube --> api & lyrics & common
    lyrics & scrobble & spotify & fake --> api
    api & data & designsystem --> model
```

See [DESIGN.md](DESIGN.md), [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), and [docs/plan/PARITY.md](docs/plan/PARITY.md).

---

<a id="install"></a>

## Install & Release Packaging

| Platform | Package / Distribution | Link / Verification |
| --- | --- | --- |
| **iOS & iPadOS (17.0+)** | `Sitara-v7.0.0-unsigned.ipa` · AltStore / SideStore feed | [AltStore Source (`site/altstore.json`)](https://muhib-karim.github.io/sitara/altstore.json) · [Releases](https://github.com/muhib-karim/sitara/releases/latest) · `SHA256SUMS.ios` |
| **Android & Android TV (8.0+ / API 26+)** | `sitara-v7.0.0.apk` *(with 16KB-aligned `arm64-v8a` & `x86_64` JNI)* | [Releases](https://github.com/muhib-karim/sitara/releases/latest) · Obtainium (`https://github.com/muhib-karim/sitara`) · `SHA256SUMS` |
| **Linux (x86_64 / arm64)** | `.deb` package + portable Uber JAR | [Releases](https://github.com/muhib-karim/sitara/releases/latest) · `SHA256SUMS.desktop-linux` |
| **macOS** | `.dmg` disk image + portable Uber JAR | [Releases](https://github.com/muhib-karim/sitara/releases/latest) · `SHA256SUMS.desktop-macos` |
| **Windows (x86_64)** | `.msi` installer + portable Uber JAR | [Releases](https://github.com/muhib-karim/sitara/releases/latest) · `SHA256SUMS.desktop-windows` |
| **Web Studio PWA** *(Browser / iOS Safari)* | Instant offline PWA (`sitara-studio-v11` SW) | [muhib-karim.github.io/sitara/studio/](https://muhib-karim.github.io/sitara/studio/) |
| **Smart TV 10-Foot Web** | Instant D-Pad & Gamepad TV stage | [muhib-karim.github.io/sitara/tv/](https://muhib-karim.github.io/sitara/tv/) |
| **Developer Native / SDK Artifacts** | `sitara-core-ios-xcframework-v7.0.0.tar.gz`, `sitara-core-native-v7.0.0.tar.gz`, `sitara-core-wasm-v7.0.0.tar.gz` | [Releases](https://github.com/muhib-karim/sitara/releases/latest) · `sha256sum -c SHA256SUMS*` |

<a id="features"></a>

## Key Capabilities

- **Carbon Studio & GPU Shaders**: Unified `DESIGN.md` tokens across all 8 surfaces (`#0E0F12` dark obsidian, `#FBF9F5` light archival paper, Starlight Gold `#F6CA70`/`#A86416`, Pure Emerald `#22C58B`/`#15803D`), API 33+ AGSL / Desktop SkSL / Apple Metal / WebGL2 `#version 300 es` shaders, WCAG AA contrast (`>= 4.5:1`), `44 pt`/`48 dp`/`38 px` touch bounds, and visibility/reduced-motion loop pausing.
- **Audiophile Signal Path, AutoEQ & DSP**: 5-node Signal Path inspector with **1-tap Pure Direct Bypass**, AutoEQ profiles (`Harman`, `AirPods Pro 2`, `XM5`, `HD 600`/`650`, `Blessing 3`, `Sundara`, etc.), USB DAC / LDAC route telemetry, **Sitara Sing** (`LR4 190 Hz` mono bass lock), **Camelot Harmonic DJ** (`1A–12B`), **Bauer Crossfeed**, **A–B Practice Loop**, and 10-band logarithmic EQ.
- **Offline Six-Script Karaoke, TTML & SponsorBlock**: Concurrent 6-provider lyrics waterfall (`LRCLIB`, `SimpMusic`, `BetterLyrics`, `KuGou`, `YouTube Music`, `.lrc`/`.ttml`), RTL Urdu/Arabic support, word-level sweep, instant offline Rust transliteration across বাংলা, हिन्दी, اردو, 日本語, 한국어, and Кириллица, plus SHA-256 privacy SponsorBlock markers & auto-skip.

## Build from source

Requires **JDK 21** & **Gradle 9.8.1** (+ Android SDK 36/37 for `:app`); **Xcode 16+** & **XcodeGen** on macOS for `ios/`; **Rust**, **`wasm-pack`**, **`cargo-ndk`**, & **Binaryen `>= v122`** for `rust/sitara-core`.

```sh
git clone https://github.com/muhib-karim/sitara.git
cd sitara

# Android & Android TV APK
gradle :app:assembleDebug
gradle :app:assembleRelease

# Native iOS & iPadOS (macOS)
bash ios/scripts/build-rust-xcframework.sh
xcodegen generate --spec ios/project.yml --project ios
xcodebuild build -project ios/Sitara.xcodeproj -scheme Sitara -configuration Release -sdk iphoneos

# Desktop (macOS / Windows / Linux) & Big-Picture TV
gradle :desktop:run
gradle :desktop:packageUberJarForCurrentOS
gradle :desktop:packageDistributionForCurrentOS

# Rust + WASM core & parity benchmarks
cargo test --manifest-path rust/sitara-core/Cargo.toml --release
cargo test --manifest-path rust/sitara-core/Cargo.toml --release --features wasm
(cd rust/sitara-core && wasm-pack build --release --target web --out-dir ../../site/studio/pkg -- --features wasm)
node rust/sitara-core/bench/bench_parity.mjs
```

## Support Sitara

Sitara is free and open-source under GPL-3.0 with zero ads, accounts, or telemetry. If Sitara improves your daily listening across iOS, Android, TV, Desktop, or Web, you can support ongoing development on **[Buy Me a Coffee](https://buymeacoffee.com/muhib.karim)**:

<p align="center">
  <a href="https://buymeacoffee.com/muhib.karim" target="_blank" rel="noopener noreferrer">
    <img src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png" alt="Buy Me a Coffee" height="48">
  </a>
</p>

## Contributing & Licence

Contributions of code, translations, and design craft are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md), and [SECURITY.md](SECURITY.md).

Sitara is free, open-source software released under the [GNU General Public License v3.0](LICENSE). Sitara is not affiliated with, endorsed by, or connected to YouTube, Google, Spotify, Apple, or Tidal. All trademarks belong to their respective owners.

<div align="center">
<br>
<img src="docs/assets/icon.svg" alt="Sitara acoustic mark" width="56">
<br>
<sub>সিতারা · ستارہ · star</sub>
</div>
