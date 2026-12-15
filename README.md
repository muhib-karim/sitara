<div align="center">

<img src="docs/assets/brand/banner.png" alt="Sitara: Your music, across every screen." width="100%">

<!-- vet-brand-kit:start -->
<p align="center">
  <img src="docs/assets/brand/logo.svg" alt="Sitara Star and Orbit logo" width="72" height="72">
</p>

<p align="center">
  <a href="https://muhib-karim.github.io/sitara/"><img src="docs/assets/brand/btn-site.svg" alt="Live Showcase"></a>
  <a href="https://muhib-karim.github.io/sitara/studio/"><img src="docs/assets/brand/btn-studio.svg" alt="Launch Web Studio"></a>
  <a href="#install"><img src="docs/assets/brand/btn-quickstart.svg" alt="Install"></a>
  <a href="#features"><img src="docs/assets/brand/btn-features.svg" alt="Features"></a>
</p>
<!-- vet-brand-kit:end -->

[![CI](https://img.shields.io/github/actions/workflow/status/muhib-karim/sitara/ci.yml?branch=main&label=CI&logo=githubactions&logoColor=white&style=flat-square)](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/muhib-karim/sitara?style=flat-square&color=FF9F1C)](https://github.com/muhib-karim/sitara/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-FF9F1C?style=flat-square)](LICENSE)
[![Platforms](https://img.shields.io/badge/platforms-Android%20%C2%B7%20macOS%20%C2%B7%20Windows%20%C2%B7%20Linux%20%C2%B7%20Web-181822?style=flat-square)](https://muhib-karim.github.io/sitara/)
[![Kotlin 2.4](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Compose-Android%20%2B%20Desktop-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/compose-multiplatform/)
[![Media3](https://img.shields.io/badge/Media3-1.10-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/media/media3)

**A flagship, open-source, multi-platform music player for Android, Desktop (macOS, Windows, Linux), and Web Studio. Built around Star & Orbit glass craft, spring physics, studio-grade DSP, word-synced karaoke lyrics, offline 6-script transliteration, and zero-telemetry local ownership.**

[Homepage](https://muhib-karim.github.io/sitara/) ·
[Web Studio PWA](https://muhib-karim.github.io/sitara/studio/) ·
[Nightly Builds](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml?query=branch%3Amain+is%3Asuccess) ·
[Architecture](docs/ARCHITECTURE.md) ·
[Design Spec](docs/design/DESIGN_SPEC.md) ·
[v3.0 Report](docs/reports/REPORT_v300.md) ·
[Project Brain](docs/PROJECT_BRAIN.md) ·
[Changelog](CHANGELOG.md)

</div>

---

<!-- vet-poster:start -->
<p align="center">
  <img src="docs/assets/brand/poster.png" alt="Sitara Multi-Platform Architecture" width="100%">
</p>
<!-- vet-poster:end -->

## One listening craft, every platform

| Platform | Stack | Highlights |
| --- | --- | --- |
| **Android** (Phone, Tablet, Foldable, Auto, Widget) | Kotlin 2.4 · Jetpack Compose · Media3 · AGSL & Haze Glass | Liquid Glass pill dock & travelling nav lens on phones, adaptive left glass rail on tablets/foldables, API 33+ AGSL refraction & artwork mesh shaders, 5-node Signal Path with 1-tap Pure Bypass, 10-foot Living Cinema Mode, 4-style Lyrics Poster Studio, Zero-Cloud Sonic DNA, Automix beat-matching, 10-band EQ + spatial soundstage, Android Auto, Glance widget, English & বাংলা. |
| **Desktop** (macOS, Windows, Linux) | Compose Multiplatform Desktop (`:desktop`) · Skiko SkSL GPU | Native 3-pane Liquid Glass studio layout with SkSL 4-node shader & Fresnel optics, `mpv` JSON-IPC + fallback audio bridge, 5-node Signal Path & 1-tap Pure Bypass, equal-power AutoMix, 10-foot Cinema lyrics stage, pure-Skia high-DPI Poster & Taste DNA PNG exporter, `Cmd/Ctrl+K` fuzzy command palette, shared YouTube Music / TTML / LRCLIB / SimpMusic / BetterLyrics / offline transliteration engines. |
| **Web Studio** (iOS, iPadOS, Browser PWA) | WebGL2 `#version 300 es` · Web Audio API DSP · Installable PWA | Full-bleed WebGL2 Liquid Glass shader stage, unified floating bottom dock, 5-node Signal Path with live Pure Bypass, Dual-Deck Equal-Power AutoMix, real 10-band `BiquadFilterNode` EQ + spatial soundstage & limiter, 4-style Lyrics Poster & Taste DNA Studio, 10-foot Cinema Mode, sequential per-word karaoke sweep, drag-and-drop local FLAC/MP3/Opus/M4A + `.lrc` playback, Sitara Connect LAN remote client. |

## What's new in Sitara v3.0 APEX

- **GPU-Accelerated Liquid Glass Across All 3 Platforms**: API 33+ **AGSL** optical refraction/Fresnel shaders on Android, **SkSL** 4-node shader & Fresnel glass on Desktop (`:desktop`), and **WebGL2 (`#version 300 es`)** ambient aurora mesh on the Homepage & Web Studio PWA (`site/studio/`).
- **5-Node Audiophile Signal Path & 1-Tap Pure Bypass**: Transparent end-to-end signal inspection (`Source → 10-Band EQ → Spatial & Warmth → Limiter & AutoMix → Audio Output`) with a live 1-tap Pure Bypass switch across Android, Desktop, and Web Studio.
- **Multi-Provider TTML Karaoke Waterfall**: Streaming TTML syllable/word & duet parser (`TtmlParser`) alongside **LRCLIB**, **SimpMusic**, **BetterLyrics**, **KuGou**, and **YouTube Music**, paired with instant offline 6-script transliteration (**বাংলা**, **हिन्दी**, **اردو RTL**, **日本語**, **한국어**, **Cyrillic**) and sequential per-word karaoke sweep.
- **10-Foot Living Cinema Mode**: Full-screen ambient stage with giant editorial karaoke lyrics, auto-hiding glass HUD, and live artwork shader backdrop on Android, Desktop, and Web Studio.
- **4-Style Lyrics Poster PNG Studio & Zero-Cloud Sonic DNA**: High-DPI shareable lyric posters (`Artwork` / `Liquid Glass`, `Colour`, `Light` / `Editorial`, `Vinyl`) and completely on-device listening archetype / circadian / loyalty Taste DNA profiles with zero telemetry or cloud accounts.
- **True Multi-Platform Suite & Studio DSP Engine**: Native **Android**, **Desktop** (`.dmg`, `.msi`, `.deb`, portable JAR with `mpv` JSON-IPC + fallback), and installable **Web Studio PWA**, powered by predictive stream prefetching, single-flight catalogue caching, beat-matched AutoMix, Mid/Side Spatial Soundstage, Smart Queue DJ, zero-permission 24-band PCM FFT spectrum tap, sub-millisecond fuzzy search, and Sitara Connect LAN remote control.

## Screenshots

<div align="center">

### Desktop (macOS · Windows · Linux) & WebGL2 Web Studio

| Desktop Liquid Glass Stage | Desktop 10-Foot Cinema Lyrics |
| :---: | :---: |
| <img src="docs/screenshots/desktop_home_stage.png" alt="Sitara Desktop 3-pane Liquid Glass stage with SkSL artwork mesh, Quick picks, and synced right-rail lyrics" width="420"> | <img src="docs/screenshots/desktop_cinema_lyrics.png" alt="Sitara Desktop 10-foot Cinema lyrics mode with SkSL aurora backdrop, duet-aligned bilingual lyrics, and orbital spectrum ring" width="420"> |

| WebGL2 Studio PWA | Web Studio 10-Foot Cinema Mode |
| :---: | :---: |
| <img src="docs/screenshots/web_studio_desktop.png" alt="Sitara Web Studio PWA with WebGL2 ambient shader, unified floating Liquid Glass dock, and sequential per-word karaoke sweep" width="420"> | <img src="docs/screenshots/web_studio_cinema.png" alt="Sitara Web Studio 10-foot Cinema Mode over pure WebGL2 shader backdrop with auto-hiding HUD" width="420"> |

### Android (Phone · Tablet · Auto · Widget)

| Home | Player | Signal Path | Lyrics | Vinyl Poster | Stats & Sonic DNA | Equaliser |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_dark.png" alt="Home with mood chips, Quick picks, Listen again and Your likes over the floating glass dock" width="140"> | <img src="docs/screenshots/player_dark.png" alt="Now Playing on the AGSL artwork mesh with Signal-Path pill, inline lyrics, and borderless Liquid Glass controls" width="140"> | <img src="docs/screenshots/audio_pipeline_dark.png" alt="5-Node Audiophile Signal Path sheet with 1-tap Pure Bypass and live DSP node badges" width="140"> | <img src="docs/screenshots/lyrics_dark.png" alt="Hero lyrics on the artwork backdrop with luminous word-synced sweep and crisp distance fade" width="140"> | <img src="docs/screenshots/lyric_card_vinyl_dark.png" alt="Vinyl style 1080x1350 Lyrics Poster studio card with spun LP sleeve and ambient bloom" width="140"> | <img src="docs/screenshots/stats_dark.png" alt="Your stats with Zero-Cloud Sonic DNA archetype card, 24-hour listening histogram, and top songs" width="140"> | <img src="docs/screenshots/equaliser_dark.png" alt="Equaliser with presets, ten band faders and spatial soundstage controls" width="140"> |

| Automix | Search | Library | Palette | বাংলা | Right to left |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/automix_dark.png" alt="Now Playing during an automix blend, the readout saying Automix, 124 to 128 BPM, 8 bars" width="140"> | <img src="docs/screenshots/search_dark.png" alt="Search with recent searches and Moods &amp; genres as colour tiles" width="140"> | <img src="docs/screenshots/library_dark.png" alt="Library with Liked songs and Downloads pinned, Your stats, Recently played, and playlists" width="140"> | <img src="docs/screenshots/palette_indigo_ink_dark.png" alt="Home in the Indigo ink palette, violet accent on ink-tinted surfaces" width="140"> | <img src="docs/screenshots/library_bn_device.png" alt="The Library in Bangla on the API 34 emulator" width="140"> | <img src="docs/screenshots/album_rtl_dark.png" alt="An album page mirrored for a right-to-left language" width="140"> |

<sub>Recorded by automated Roborazzi verification, headless 2x Retina Skia renders, and Playwright Chromium WebGL2 captures. Light theme, 200% font scale, and accessibility captures live in <code>docs/screenshots/</code>.</sub>

</div>

## Rust Acceleration Core (`rust/sitara-core`)

`rust/sitara-core` provides a fat-LTO Rust acceleration library targeting both **C-ABI (`cdylib`/`staticlib` + `include/sitara_core.h`)** for native Android/Desktop bridges and **WebAssembly (`wasm-pack` web/nodejs)** transparently wired into the Web Studio PWA via `site/studio/sitara-core-bridge.js` with a 100%-parity pure-JS fallback (`SITARA_FORCE_JS=1`).

- **Streaming DSP (`src/dsp.rs`)**: Zero-allocation 256–4096-point Radix-2 Cooley-Tukey FFT, 24-band logarithmic perceptual spectrum, gated BS.1770 RMS-LUFS loudness estimator, and spectral-flux beat-energy detector (**2.33x faster**: `997.22 µs → 427.91 µs` per 32-window batch).
- **Synced Lyrics (`src/lyrics.rs`)**: Linear-time LRC, enhanced word-timed LRC, and W3C/Apple Music TTML parser plus **O(log N)** binary-search active-line cursor (**11.26x faster** lookup over 400 lines: `1.16 µs → 0.10 µs`, **1.22x faster** LRC parse).
- **Pre-Indexed Fuzzy Library Search (`src/search.rs`)**: Stateful `WasmLibraryIndex` with 64-bit ASCII bitmask prefiltering and Unicode accent folding across 10,000 tracks (**61.18x faster** vs legacy `.includes()` scan `1,795.25 µs → 29.34 µs`; **1,239.83x faster** vs unindexed JS fuzzy `36,381.01 µs → 29.34 µs`).
- **Web Studio & Kotlin Core Hardening**: O(1) track-ID map eliminating O(N²) playlist lookups, O(1)-delta cached karaoke DOM updates at 60fps, `DocumentFragment` track-list batching, reconnect polling timer cleanup, reusable palette-sampling canvas, `AmbientShaderEngine.dispose()` WebGL cleanup, and hoisted artist/count indexes in `MatchScore.kt` and `LibraryOrder.kt`.

## Features

| Area | Capabilities |
| --- | --- |
| **Visuals & Adaptive UI** | Unified floating glass pill dock on phones (folds on scroll) · Adaptive left glass navigation rail on tablets, foldables & ChromeOS · Living Ambient Orbital Canvas · Harmonic 48-bar Waveform Scrubber · 7 curated palettes + Material You + From Artwork + Pure AMOLED black · Contrast checked to >= 4.5:1 across every surface · Reduced motion mode |
| **Lyrics & Languages** | Multi-source lookup (LRCLIB, KuGou, YouTube Music) · Word-by-word karaoke sweep for enhanced LRC · **Instant offline 6-script transliteration** (Bangla, Hindi, Urdu, Japanese, Korean, Cyrillic) · Line-by-line translation (MyMemory) · Synced timing offset (±5 s) · 1080 × 1350 shareable lyric cards · Full English & বাংলা UI + RTL mirroring |
| **Studio Audio & Playback** | Media3 background service + persistent queue · Multi-slot predictive stream prefetch + resolver fallback (NewPipeExtractor -> visionOS -> iOS) · Beat-matched **Automix** over 4/8/16 bars · **Smart Queue DJ** tempo flow ordering · **10-band Equaliser** (31 Hz–16 kHz, ±12 dB) + preamp + soft-knee limiter · **Mid/Side Spatial Soundstage** with 120 Hz bass mono-lock · Loudness normalisation (−14 LUFS) · Crossfade + gapless albums · Independent speed (0.5×–2×) & pitch (±6 st) · Sleep timer with 8 s exponential silence fade · Zero-permission 24-band PCM FFT spectrum tap |
| **Library, Offline & Portability** | On-device Room database · Local phone music (MediaStore + SAF folders) · Offline downloads with Wi-Fi-only guard, storage cap (2–25 GB oldest-first eviction), and auto-download likes · Tagged `.opus` / `.m4a` + `.lrc` export · Playlist imports from YouTube, Spotify public lists, M3U & CSV · Versioned JSON backup & restore · Listening stats + ListenBrainz & Last.fm scrobbling · QR code & image card sharing |
| **Everywhere & Multi-Platform** | **Native Desktop app** (macOS, Windows, Linux via Compose Multiplatform) · **Installable Web Studio PWA** (iOS, iPadOS, browser) · **Sitara Connect** zero-cloud LAN Wi-Fi remote control with 6-digit PIN · **Android Auto** browse & voice · **Glance Home Widget** · Launcher shortcuts & themed monochrome icon |

## Architecture

Sitara separates pure Kotlin domain logic, sources, lyrics, transliteration, fuzzy search, and caching from platform shells so **Android** (`:app`), **Desktop** (`:desktop`), and **Web Studio** (`site/studio/`) evolve cleanly in lockstep.

```mermaid
graph TD
    app[":app (Android)"]
    desktop[":desktop (macOS / Windows / Linux)"]
    web["site/studio (Web Studio PWA)"]

    subgraph Features
        home[":feature:home"]
        search[":feature:search"]
        library[":feature:library"]
        player[":feature:player"]
        settings[":feature:settings"]
    end

    subgraph Core
        designsystem[":core:designsystem"]
        coreplayer[":core:player (Media3 · DSP · Automix · Connect)"]
        data[":core:data (Room · DataStore · Backups · Export)"]
        common[":core:common (FuzzySearch · InstantCache)"]
        model[":core:model"]
    end

    subgraph Sources
        api[":source:api"]
        youtube[":source:youtube"]
        lyrics[":source:lyrics (LRCLIB · KuGou · Transliterator)"]
        scrobble[":source:scrobble"]
        spotify[":source:spotify"]
        fake[":source:fake"]
    end

    app --> home & search & library & player & settings
    app --> coreplayer & data & youtube & lyrics & scrobble & spotify & common
    desktop --> model & common & api & youtube & lyrics & scrobble & spotify & fake
    home & search & library & player & settings --> designsystem & model
    player --> lyrics
    coreplayer --> api & model
    youtube --> api & lyrics
    lyrics & scrobble & spotify & fake --> api
    api & data & designsystem --> model
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/design/DESIGN_SPEC.md](docs/design/DESIGN_SPEC.md) for deep technical documentation.

## Install

- **Web Studio (instant, any device):** Open [muhib-karim.github.io/sitara/studio/](https://muhib-karim.github.io/sitara/studio/) and choose **Install App** / **Add to Home Screen**.
- **Android (8.0+ / API 26+):** Download `sitara-vX.Y.Z.apk` and `SHA256SUMS` from [Releases](https://github.com/muhib-karim/sitara/releases) (or track via Obtainium: `https://github.com/muhib-karim/sitara`). Nightly debug APKs are attached to every green [CI run](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml?query=branch%3Amain+is%3Asuccess).
- **Desktop (macOS, Windows, Linux):** Download native installers (`.dmg`, `.msi`, `.deb`) or portable JAR from [Releases](https://github.com/muhib-karim/sitara/releases) or CI artifacts.

## Build from source

Requires **JDK 21** and **Gradle 9.8** (plus Android SDK 37 for `:app`).

```sh
git clone https://github.com/muhib-karim/sitara.git
cd sitara

# Android debug APK
gradle :app:assembleDebug

# Run Sitara Desktop natively (macOS / Windows / Linux)
gradle :desktop:run

# Build portable Desktop JAR or native OS installer
gradle :desktop:packageUberJarForCurrentOS
gradle :desktop:packageDistributionForCurrentOS

# Run the entire test suite & screenshot verification
gradle test
gradle :app:verifyRoborazziDebug
```

## Contributing & Licence

Contributions of code, translations, and design feedback are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md), and [SECURITY.md](SECURITY.md).

Sitara is free, open-source software released under the [GNU General Public License v3.0](LICENSE). Sitara is not affiliated with, endorsed by, or connected to YouTube, Google, Spotify, or Apple. All trademarks belong to their respective owners.

<div align="center">
<br>
<img src="docs/assets/icon.svg" alt="Sitara Star and Orbit mark" width="56">
<br>
<sub>সিতারা · ستارہ · star</sub>
</div>
