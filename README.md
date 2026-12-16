<div align="center">

<img src="docs/assets/brand/banner.png" alt="Sitara v5.0: Your music, across every screen." width="100%">

<!-- vet-brand-kit:start -->
<p align="center">
  <img src="docs/assets/brand/logo.svg" alt="Sitara v5.0 Star and Orbit jewel logo" width="76" height="76">
</p>

<p align="center">
  <a href="https://muhib-karim.github.io/sitara/"><img src="docs/assets/brand/btn-site.svg" alt="Live Showcase"></a>
  <a href="https://muhib-karim.github.io/sitara/studio/"><img src="docs/assets/brand/btn-studio.svg" alt="Launch Web Studio"></a>
  <a href="#install"><img src="docs/assets/brand/btn-quickstart.svg" alt="Install v5.0"></a>
  <a href="#features"><img src="docs/assets/brand/btn-features.svg" alt="Features"></a>
</p>
<!-- vet-brand-kit:end -->

[![CI](https://img.shields.io/github/actions/workflow/status/muhib-karim/sitara/ci.yml?branch=main&label=CI&logo=githubactions&logoColor=white&style=flat-square)](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/muhib-karim/sitara?style=flat-square&color=F5B841)](https://github.com/muhib-karim/sitara/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-F5B841?style=flat-square)](LICENSE)
[![Platforms](https://img.shields.io/badge/platforms-Android%20%C2%B7%20macOS%20%C2%B7%20Windows%20%C2%B7%20Linux%20%C2%B7%20Web-0D101B?style=flat-square)](https://muhib-karim.github.io/sitara/)
[![Kotlin 2.4](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Rust + WASM](https://img.shields.io/badge/Rust-SIMD128%20WASM%20%2B%20JNI-DEA584?style=flat-square&logo=rust&logoColor=white)](rust/sitara-core)
[![Compose](https://img.shields.io/badge/Compose-Android%20%2B%20Desktop-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/compose-multiplatform/)
[![Media3](https://img.shields.io/badge/Media3-1.10-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/media/media3)

**An open-source, multi-platform music studio for Android, Desktop (macOS, Windows, Linux), and Web Studio PWA — pairing optical Liquid Glass craft and a fat-LTO Rust SIMD128/JNI acoustic engine with AutoEQ headphone profiles, SponsorBlock, 6-script karaoke, and zero-telemetry ownership.**

[Homepage](https://muhib-karim.github.io/sitara/) ·
[Web Studio PWA](https://muhib-karim.github.io/sitara/studio/) ·
[v5.0 Architecture Report](docs/reports/REPORT_v500.md) ·
[Releases](https://github.com/muhib-karim/sitara/releases) ·
[Architecture](docs/ARCHITECTURE.md) ·
[Design Spec](docs/design/DESIGN_SPEC.md) ·
[Feature Parity](docs/plan/PARITY.md) ·
[Project Brain](docs/PROJECT_BRAIN.md) ·
[Changelog](CHANGELOG.md)

</div>

---

<!-- vet-poster:start -->
<p align="center">
  <img src="docs/assets/brand/poster.png" alt="Sitara v5.0 Multi-Platform Architecture Poster" width="100%">
</p>
<!-- vet-poster:end -->

## One listening craft, every platform

| Platform | Stack | Highlights |
| --- | --- | --- |
| **Android** *(Phone · Tablet · Foldable · Auto · Widget)* | Kotlin 2.4 · Jetpack Compose · Media3 1.10 · Rust JNI · AGSL & Haze | Theme Engine 5.0 (Obsidian Dark `#090A0D`, Warm Alabaster `#FAF9F7`, Pure OLED, Starlight Gold `#F5B841`/`#9A5600`, Liquid Glass/Minimal/OLED), API 33+ AGSL Fresnel refraction, **USB DAC / Wired / Bluetooth LDAC** hardware route detection, **AutoEQ** profiles (`Harman Reference`, `AirPods Pro 2`, `Sony WH-1000XM5`, `HD 600`/`650`, `Blessing 3`, `EarPods`), **SponsorBlock** SHA-256 prefix skip + scrubber markers, **3 Art Modes** (`Sleeve`, `Full-Bleed`, `Vinyl`), **Sitara Sing** vocal fader, **Harmonic Camelot DJ**, **Bauer Crossfeed**, **A–B Practice Loop**, 5-node Signal Path + Pure Bypass, 4-style Lyrics Poster Studio, Zero-Cloud Sonic DNA, Automix, Android Auto, Glance widget, full English & বাংলা UI. |
| **Desktop** *(macOS · Windows · Linux)* | Compose Multiplatform (`:desktop`) · Skiko SkSL · Rust JNI · `mpv` IPC | Native 3-pane Liquid Glass workstation (`macOS` / `Windows` pipe + `mpv` JSON-IPC + fallback), SkSL ambient mesh shaders, **EqualizerStage** (`5×2` AutoEQ grid + real-time Bézier curve + 10-band faders + Spatial + Warmth + Bauer Crossfeed + A–B Loop + Sleep Timer), **Discord Rich Presence** IPC (`DesktopDiscordRpc`), **SponsorBlock** auto-skip (`DesktopSponsorBlock`), Photon Signal Path modal + LUFS telemetry + 1-tap Pure Bypass, 10-foot Cinema lyrics (`Sleeve`/`Full-Bleed`/`Vinyl`), pure-Skia Poster & Taste DNA PNG exporter, `Cmd/Ctrl+K` native Rust JNI command palette (`102,060×` 100k speedup). |
| **Web Studio PWA** *(iOS · iPadOS · Browser)* | WebGL2 `#version 300 es` · `308 KB` Rust SIMD128 WASM · Web Audio API | Zero-install PWA (`sitara-studio-v8`) with velvet WebGL2 shaders, pre-warmed `WasmLibraryIndex`, **WasmStudioDspChain** (10-band EQ + AutoEQ + Sing + Crossfeed + Spatial + Warmth), **SponsorBlock** timeline markers & auto-skip, multi-tab **`BroadcastChannel` LAN Jam v2** (`Host` / `Join` / `Sync`) + Sitara Connect LAN remote client, Dual-Deck Equal-Power AutoMix, sequential per-word karaoke sweep, local FLAC/MP3/Opus/M4A + `.lrc`/`.ttml` playback, Poster Studio & Taste DNA replay PNG export, self-hosted `Inter` typography, WCAG AA Warm Alabaster Light contrast. |

---

## Performance & Competitive Advantage

Sitara **v5.0.0** outperforms **BitChord, Metrolist, Meld, Spotify, Tidal, and Apple Music** on local compute transparency, acoustic configurability, zero-account privacy, and multi-platform open-source craft — powered by fat-LTO Rust SIMD128 WebAssembly + native JNI (`rust/sitara-core` v5.0.0):

| Capability | Sitara v5.0.0 | BitChord | Metrolist | Meld | Spotify / Apple / Tidal |
| --- | :---: | :---: | :---: | :---: | :---: |
| **Platforms from One Shared Core** | **Android · macOS · Win · Linux · WebGL2 PWA** | Android only | Android only | Android only | Closed cloud apps *(Apple no Linux; no open PWA)* |
| **DSP Transparency & Pure Bypass** | **Photon Signal Path + −14 LUFS + 1-tap Pure Bypass** | ~ | — | — | Opaque / system dependent |
| **AutoEQ + 10-Band + Crossfeed + Sing** | **All 4 built-in** *(LR4 190 Hz + Bauer bs2b)* | 10-band EQ only | Partial EQ | Partial EQ | Fixed presets / closed codecs |
| **SponsorBlock Audio Segment Skip** | **Y** *(SHA-256 privacy prefix + scrubber markers)* | ~ | ~ | ~ | — |
| **Offline 6-Script Karaokes & TTML** | **বাংলা · हिन्दी · اردو RTL · 日本語 · 한국어 · Cyrillic** | ~ | Partial | — | Closed / account-locked |
| **Harmonic Camelot DJ & A–B Practice Loop** | **Goertzel 1A–12B + BPM + A–B bounds** | — | — | — | — *(AutoMix cloud-only)* |
| **Zero-Cloud Library, Stats & Taste DNA** | **Schema v2 JSON + Local files + `.opus`/`.m4a` export** | Backup only | Backup only | Backup only | Cloud lock-in & telemetry |
| **100k Track Search Engine Speedup** | **`2.60 µs` JNI (`102,060×`) · `4.24 µs` WASM (`4,531×`)** | JVM scan | JVM scan | JVM scan | Remote cloud round-trip |

| Verified Cloud Hardware Benchmark | Baseline | Sitara v5.0.0 | Gain |
| --- | --- | --- | --- |
| **100,000-track OpenJDK 21 JNI Search** (`SitaraNativeCore` + Linux `.so`) | `265,473.44 µs` *(JVM `FuzzySearch`)* | **`2.60 µs`** *(vs JVM contains `28,214.62 µs`)* | **`102,060.0×` faster** |
| **10,000-track Rust WASM Fuzzy Search** (`wasm-node` Binaryen v122) | `38,075.96 µs` *(unindexed JS)* | **`5.59 µs`** *(vs legacy scan `2,099.95 µs`)* | **`6,811.49×` faster** |
| **100,000-track 2-Tier 3-Gram Search** (`wasm-node` SIMD128) | `19,209.07 µs` *(linear scan)* | **`4.24 µs`** *(JS 3-gram `7.73 µs`)* | **`4,531.05×` faster** |
| **OKLCH 48×48 Palette Extraction** (`wasm-node` vs JS) | `935.19 µs` *(JS)* | **`104.05 µs`** | **`8.99×` faster** |
| **Streaming 32×256-pt Radix-2 FFT + LUFS + Beat** (`wasm-node` vs JS) | `1,237.34 µs` *(JS)* | **`624.41 µs`** | **`1.98×` faster** |
| **Offline 6-Script Bangla Transliteration** (`wasm-node`) | — | **`4.74 µs / line`** | Zero allocations |
| **Strict Production & Test Footprint** | `19,788` `main` `.kt/.js/.css/.html` (`83` files) | `+ 7,187` Rust lines (`9` files) | **`23,284`** Kotlin test lines (`168` files) |
| **Packaged Release Binaries** (Colab-built & verified) | **`7.7 MiB`** R8 APK (`8,028,033 B`, 3 ABIs) | **`42.3 MiB`** JAR (`44,389,840 B`) | **`58.4 MiB`** DEB (`61,242,026 B`) + `308 KB` WASM |

- **Native JNI & WebAssembly Core (`rust/sitara-core`)**: Fat-LTO Rust targeting **Android JNI** (`arm64-v8a`, `armeabi-v7a`, `x86_64`), **Desktop JNI** (`Linux x86_64`, `Windows x86_64` `sitara_core.dll`, `macOS` build target), **C-ABI** (`include/sitara_core.h`), and **`308,443 B` Binaryen v122 `-O4` SIMD128 WebAssembly** (`site/studio/pkg/sitara_core_bg.wasm`), wired transparently into JVM/Android via `SitaraNativeCore` and Web via `sitara-core-bridge.js` (`SITARA_FORCE_JS=1` bit-exact fallback).

---

## Screenshots

<div align="center">

### Desktop (macOS · Windows · Linux) & WebGL2 Web Studio

| Desktop Liquid Glass Stage | Desktop 10-Foot Cinema Lyrics | Desktop AutoEQ & 10-Band Equalizer |
| :---: | :---: | :---: |
| <img src="docs/screenshots/desktop_home_stage.png" alt="Sitara v5.0 Desktop 3-pane Liquid Glass stage with SkSL artwork mesh, Quick picks, and synced right-rail lyrics" width="280"> | <img src="docs/screenshots/desktop_cinema_lyrics.png" alt="Sitara v5.0 Desktop 10-foot Cinema lyrics mode with SkSL aurora backdrop, harmonic ribbon, and multilingual lyrics" width="280"> | <img src="docs/screenshots/desktop_equalizer.png" alt="Sitara v5.0 Desktop Equalizer with 5x2 AutoEQ headphone targets, Bézier response curve, 10-band faders, Crossfeed, A-B loop, and Sleep Timer" width="280"> |

| WebGL2 Studio PWA *(Obsidian Dark)* | WebGL2 Studio *(Warm Alabaster Light)* | Web Studio 10-Foot Cinema Mode |
| :---: | :---: | :---: |
| <img src="docs/screenshots/web_studio_desktop.png" alt="Sitara v5.0 Web Studio PWA in Obsidian Dark and Starlight Gold with WebGL2 shader and sequential per-word karaoke sweep" width="280"> | <img src="docs/screenshots/web_studio_light.png" alt="Sitara v5.0 Web Studio PWA in Warm Alabaster Light with WCAG AA contrast and optical glass dock" width="280"> | <img src="docs/screenshots/web_studio_cinema.png" alt="Sitara v5.0 Web Studio 10-foot Cinema Mode over pure WebGL2 shader backdrop with auto-hiding HUD" width="280"> |

### Android (Phone · Tablet · Auto · Widget)

| Home | Player | Signal Path | Lyrics | Vinyl Poster | Stats & Sonic DNA | Equalizer |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_dark.png" alt="Home with mood chips, Featured spotlight, Listen again and Your likes over the floating glass dock" width="140"> | <img src="docs/screenshots/player_dark.png" alt="Now Playing on the AGSL artwork mesh with Signal-Path pill, inline lyrics, and borderless Liquid Glass controls" width="140"> | <img src="docs/screenshots/audio_pipeline_dark.png" alt="5-Node Audiophile Signal Path sheet with 1-tap Pure Bypass and live DSP node badges" width="140"> | <img src="docs/screenshots/lyrics_dark.png" alt="Hero lyrics on the artwork backdrop with luminous word-synced sweep and WCAG AA legibility" width="140"> | <img src="docs/screenshots/lyric_card_vinyl_dark.png" alt="Vinyl style 1080x1350 Lyrics Poster studio card with spun LP sleeve and ambient bloom" width="140"> | <img src="docs/screenshots/stats_dark.png" alt="Your stats with Zero-Cloud Sonic DNA archetype card, 24-hour listening histogram, and top songs" width="140"> | <img src="docs/screenshots/equaliser_dark.png" alt="Equalizer with AutoEQ headphone profiles, ten band faders, and spatial soundstage controls" width="140"> |

| Automix | Search | Library | Palette | বাংলা | Right to left |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/automix_dark.png" alt="Now Playing during an automix blend, the readout saying Automix, 124 to 128 BPM, 8 bars" width="140"> | <img src="docs/screenshots/search_dark.png" alt="Search with recent searches and Moods &amp; genres above a crisp opaque-scrimmed Liquid Glass mini-player" width="140"> | <img src="docs/screenshots/library_dark.png" alt="Library with Liked songs, Downloads, Your stats, On this phone, and playlists" width="140"> | <img src="docs/screenshots/palette_indigo_ink_dark.png" alt="Appearance in Indigo Ink violet palette on ink-tinted surfaces" width="140"> | <img src="docs/screenshots/library_bn_device.png" alt="The Library in Bangla on the API 34 emulator" width="140"> | <img src="docs/screenshots/album_rtl_dark.png" alt="An album page mirrored for a right-to-left language" width="140"> |

<sub>Verified across `1,475/1,475` Kotlin/Gradle tests (`946` module + `21` Desktop + `508` Android `app`), `29/29` Rust crate tests, `201` Roborazzi visual baselines, `6` Desktop `2880×1800` Retina renders, `4` Playwright Chromium WebGL2/WASM audits (`errors=0`, `fails=0`, `0px` overflows), OpenJDK 21 live `JniProbe`, Node v22 `PARITY_OK`, and **23/23 Visual QA PASS (`0 POLISH · 0 FAIL`)**. Light theme, 200% font scale, and RTL captures live in <code>docs/screenshots/</code>.</sub>

</div>

---

## Features

| Area | Capabilities |
| --- | --- |
| **Theme Engine 5.0 & GPU Shaders** | Obsidian Dark (`#090A0D`), Warm Alabaster Light (`#FAF9F7`), Pure OLED (`#000000`), and Starlight Gold (`#F5B841`/`#874B00`) across Android, Desktop & Web · 3 Material Modes (`Liquid Glass` · `Studio Minimal` · `Pure OLED`) · API 33+ AGSL / Desktop SkSL / WebGL2 `#version 300 es` velvet shaders + OKLCH clamped artwork mesh · Floating glass dock & travelling lens · Adaptive tablet/foldable rail · Verified WCAG AA contrast (`>= 4.5:1`) |
| **Audiophile Signal Path, AutoEQ & DSP** | **5-node Photon Signal Path** with continuous conduit spine & live **1-tap Pure Bypass** · **AutoEQ headphone compensation** (`Harman Reference`, `AirPods Pro 2`, `Sony WH-1000XM5`, `HD 600`/`650`, `Blessing 3`, `Sundara`, etc.) · **USB DAC** / Wired / LDAC hardware route badge · **Sitara Sing** (`0–100%` Mid-Side vocal cut preserving sub-`190 Hz` mono bass via LR4 crossover) · **Harmonic Camelot DJ** (`1A–12B` Goertzel chromagram + BPM + `SmartQueueDj`) · **Bauer Crossfeed** · **A–B Practice Loop** · 10-band EQ (`±12 dB`) + preamp + `4×` True Peak limiter + `-14 LUFS` + Spatial + Automix |
| **Lyrics, Karaoke, SponsorBlock & Scripts** | 6-source concurrent lyrics waterfall (**LRCLIB**, **SimpMusic**, **BetterLyrics**, **KuGou**, **YouTube Music**, local `.lrc`/`.ttml`) · **TTML syllable/word & duet parser** · Leak-proof sequential per-word karaoke sweep · **Instant offline 6-script transliteration** (বাংলা, हिन्दी, اردو RTL, 日本語, 한국어, Cyrillic) · **SponsorBlock** privacy-preserving prefix skip + scrubber markers · Line-by-line translation (MyMemory) · Synced timing offset (`±5 s`) · Full English & বাংলা UI + RTL mirroring |
| **Cinema, Posters, Jam & Sonic DNA** | **10-Foot Living Cinema Mode** with 3 art modes (`Sleeve`, `Full-Bleed`, `Vinyl`) & auto-hiding HUD · **4-Style Lyrics Poster PNG Studio** · **Zero-Cloud Sonic DNA** archetype, circadian histogram, diversity & loyalty analytics · **Sitara Connect LAN Remote v2** (6-digit PIN) & Web Studio **`BroadcastChannel` LAN Jam v2** · Desktop **Discord Rich Presence** (`DesktopDiscordRpc`) |
| **Library, Offline & Portability** | On-device Room database · Local phone music (MediaStore + SAF folders) · Offline downloads with Wi-Fi guard, storage cap (`2–25 GB`) & tagged `.opus`/`.m4a` + `.lrc` export · Playlist import across YouTube, Spotify Track/Playlist, M3U, PLS, XSPF & CSV · Cross-platform Schema v2 JSON backup & restore · ListenBrainz & Last.fm scrobbling · Android Auto · Glance Home Widget · QR sharing |

---

## Architecture

Pure Kotlin domain, source, lyrics, search, and cache modules (`:core:*`, `:source:*`) plus the fat-LTO Rust acceleration core (`rust/sitara-core`) power **Android** (`:app`), **Desktop** (`:desktop`), and **Web Studio PWA** (`site/studio/`) cleanly in lockstep.

```mermaid
graph TD
    app[":app (Android · AGSL · Media3)"]
    desktop[":desktop (macOS · Windows · Linux · SkSL)"]
    web["site/studio (WebGL2 PWA · shared.js · glass.css)"]
    rust["rust/sitara-core v5.0 (JNI + C-ABI + 308KB SIMD128 WASM)"]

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

    app --> home & search & library & player & settings
    app --> coreplayer & data & youtube & lyrics & scrobble & spotify & common
    desktop --> model & common & api & youtube & lyrics & scrobble & spotify & fake & rust
    web --> rust
    home & search & library & player & settings --> designsystem & model
    player --> lyrics
    coreplayer --> api & model
    youtube --> api & lyrics & common
    lyrics & scrobble & spotify & fake --> api
    api & data & designsystem --> model
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), [docs/design/DESIGN_SPEC.md](docs/design/DESIGN_SPEC.md), and [docs/plan/PARITY.md](docs/plan/PARITY.md) for deep technical documentation.

---

## Install

- **Web Studio PWA (instant, any device):** Open [muhib-karim.github.io/sitara/studio/](https://muhib-karim.github.io/sitara/studio/) and choose **Install App** / **Add to Home Screen**.
- **Android (8.0+ / API 26+):** Download `sitara-v5.0.0.apk` and `SHA256SUMS` from [Releases](https://github.com/muhib-karim/sitara/releases) (or track via Obtainium: `https://github.com/muhib-karim/sitara`).
- **Desktop (macOS, Windows, Linux):** Download Linux `.deb` (`sitara_5.0.0_amd64.deb`), portable `Sitara-linux-x64-5.0.0.jar`, prebuilt native JNI/C-ABI archive (`sitara-core-native-v5.0.0.tar.gz`), or SIMD128 WASM package (`sitara-core-wasm-v5.0.0.tar.gz`) from [Releases](https://github.com/muhib-karim/sitara/releases).

## Build from source

Requires **JDK 21** and **Gradle 9.8.1** (plus Android SDK 37 for `:app`; Rust + `wasm-pack` + Binaryen v122+ for rebuilding `rust/sitara-core`).

```sh
git clone https://github.com/muhib-karim/sitara.git
cd sitara

# Android APK (debug / release)
gradle :app:assembleDebug
gradle :app:assembleRelease

# Run Sitara Desktop natively or package OS installer / portable JAR
gradle :desktop:run
gradle :desktop:packageUberJarForCurrentOS
gradle :desktop:packageDistributionForCurrentOS

# Rust + WebAssembly acceleration core
cargo test --manifest-path rust/sitara-core/Cargo.toml --release
cargo test --manifest-path rust/sitara-core/Cargo.toml --release --features wasm
(cd rust/sitara-core && wasm-pack build --target web --out-dir ../../site/studio/pkg -- --features wasm)

# Full verification suite
gradle test --continue
gradle :app:verifyRoborazziDebug
node rust/sitara-core/bench/bench_parity.mjs
```

## Contributing & Licence

Contributions of code, translations, and design craft are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md), and [SECURITY.md](SECURITY.md).

Sitara is free, open-source software released under the [GNU General Public License v3.0](LICENSE). Sitara is not affiliated with, endorsed by, or connected to YouTube, Google, Spotify, Apple, or Tidal. All trademarks belong to their respective owners.

<div align="center">
<br>
<img src="docs/assets/icon.svg" alt="Sitara Star and Orbit jewel mark" width="56">
<br>
<sub>সিতারা · ستارہ · star</sub>
</div>
