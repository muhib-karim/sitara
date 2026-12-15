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
[![Rust + WASM](https://img.shields.io/badge/Rust-WASM%20%2B%20C--ABI-DEA584?style=flat-square&logo=rust&logoColor=white)](rust/sitara-core)
[![Compose](https://img.shields.io/badge/Compose-Android%20%2B%20Desktop-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/compose-multiplatform/)
[![Media3](https://img.shields.io/badge/Media3-1.10-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/media/media3)

**An open-source, multi-platform music player for Android, Desktop (macOS, Windows, Linux), and Web Studio PWA — pairing GPU Liquid Glass craft and a fat-LTO Rust/WASM engine with audiophile DSP, word-synced multilingual karaoke, and zero-telemetry local ownership.**

[Homepage](https://muhib-karim.github.io/sitara/) ·
[Web Studio PWA](https://muhib-karim.github.io/sitara/studio/) ·
[Releases](https://github.com/muhib-karim/sitara/releases) ·
[Architecture](docs/ARCHITECTURE.md) ·
[Design Spec](docs/design/DESIGN_SPEC.md) ·
[Feature Parity](docs/plan/PARITY.md) ·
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
| **Android** *(Phone · Tablet · Foldable · Auto · Widget)* | Kotlin 2.4 · Jetpack Compose · Media3 1.10 · AGSL & Haze | API 33+ AGSL refraction & artwork mesh shaders, floating Liquid Glass dock & travelling nav lens (adaptive left rail on tablets/foldables), 5-node Signal Path + 1-tap Pure Bypass, 10-foot Cinema Mode, 4-style Lyrics Poster Studio, Zero-Cloud Sonic DNA, beat-matched Automix, 10-band EQ + Mid/Side Spatial Soundstage, Android Auto, Glance widget, full English & বাংলা UI. |
| **Desktop** *(macOS · Windows · Linux)* | Compose Multiplatform (`:desktop`) · Skiko SkSL · `mpv` IPC | Native 3-pane Liquid Glass studio with 4-node SkSL shader & Fresnel optics, `mpv` JSON-IPC + `ffplay`/`vlc` audio bridge, 5-node Signal Path & 1-tap Pure Bypass, equal-power AutoMix, 10-foot Cinema stage, pure-Skia high-DPI Poster & Taste DNA PNG exporter, `Cmd/Ctrl+K` fuzzy command palette, shared YouTube Music / TTML / offline transliteration engines. |
| **Web Studio PWA** *(iOS · iPadOS · Browser)* | WebGL2 `#version 300 es` · Rust WASM · Web Audio API | Full-bleed WebGL2 ambient shader stage, unified floating Liquid Glass dock, live `194 KB` fat-LTO Rust WebAssembly DSP/lyrics/search core (with 100%-parity JS fallback), 5-node Signal Path + Pure Bypass, Dual-Deck Equal-Power AutoMix, 10-band `BiquadFilterNode` EQ, 4-style Poster & Taste DNA Studio, 10-foot Cinema Mode, sequential per-word karaoke sweep, local FLAC/MP3/Opus/M4A + `.lrc`/`.ttml` playback, Sitara Connect LAN client. |

---

## Performance & Engineering Discipline

Sitara pairs **zero-overhead Rust acceleration** with a **radically lean, deduplicated multi-platform codebase** — engineered to feel instantaneous on every screen without bloat, cloud accounts, or telemetry.

| Benchmark / Metric | Baseline | Sitara v3.0 APEX | Gain |
| --- | --- | --- | --- |
| **10,000-track Fuzzy Library Search** (`rust/sitara-core` WASM) | `2.03–55.13 ms` *(legacy / JS fuzzy)* | **`30.9 µs`** | **`65.7×–1,785.8×` faster** |
| **Active Synced Lyric Lookup** (400-line binary cursor) | `1.59 µs` *(linear scan)* | **`0.31–0.44 µs`** | **`3.7×–5.2×` faster** |
| **Streaming 32×256-pt Radix-2 FFT + LUFS + Beat Flux** | `1.16 ms` | **`0.47 ms`** | **`2.50×` faster** |
| **Production Code Footprint** (Android + Desktop + Web) | `63,967` lines *(224 files)* | **`30,106` lines** *(186 files + `1,908` Rust, `22,104` tests)* | **`-52.9%` leaner** *(zero features cut)* |
| **Web Studio Runtime Bundle** (`glass.css` + `shared.js` + WASM) | `14,493` lines *(JS/CSS/HTML)* | **`4,464` lines** + `194 KB` `.wasm` | **`-69.2%` leaner** |
| **Minified Android Release APK** (`:app:assembleRelease` R8) | — | **`6.3 MB`** *(25 MB debug · 42 MB Desktop JAR)* | **Single-file install** |

- **Native & WebAssembly Core (`rust/sitara-core`)**: Fat-LTO Rust targeting both **C-ABI** (`cdylib`/`staticlib` + `include/sitara_core.h`) and **WebAssembly** (`site/studio/pkg/sitara_core_bg.wasm`), transparently wired into Web Studio via `sitara-core-bridge.js` with bit-exact JS fallback (`SITARA_FORCE_JS=1`).
- **Hot-Path Hardening**: O(1) track-ID maps, O(1)-delta 60fps karaoke DOM updates, `DocumentFragment` list batching, zero-permission 24-band PCM FFT draw-phase rendering (0 Compose recompositions), `AmbientShaderEngine.dispose()`, and hoisted Kotlin artist/count indexes in `MatchScore` and `LibraryOrder`.

---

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

<sub>Verified by 200+ automated Roborazzi visual baselines, headless 2× Retina Skia renders, and Playwright Chromium WebGL2 + WASM audits. Light theme, 200% font scale, and RTL captures live in <code>docs/screenshots/</code>.</sub>

</div>

---

## Features

| Area | Capabilities |
| --- | --- |
| **Liquid Glass & GPU Shaders** | API 33+ AGSL optical refraction/Fresnel & smoothstep artwork mesh on Android · 4-node SkSL shader & Fresnel optics on Desktop · WebGL2 `#version 300 es` ambient mesh on Web · Floating glass pill dock & travelling nav lens · Adaptive tablet/foldable rail · 7 calibrated palettes + Material You + From Artwork + Pure AMOLED black · WCAG AA contrast (`>= 4.5:1`) · Reduced motion |
| **Audiophile Signal Path & DSP** | **5-node Photon Signal Path** (`Source → 10-Band EQ → Spatial & Warmth → Limiter & AutoMix → Output`) with live **1-tap Pure Bypass** · 10-band parametric EQ (`31 Hz–16 kHz`, `±12 dB`) + preamp + soft-knee limiter · **Mid/Side Spatial Soundstage** with `120 Hz` bass mono-lock & analog warmth · Beat-matched **Automix** (4/8/16 bars) · **Smart Queue DJ** harmonic tempo flow · Loudness normalisation (`−14 LUFS`) · Gapless playback · Independent speed (`0.5×–2×`) & pitch (`±6 st`) · Sleep timer with 8 s silence fade · Zero-permission 24-band FFT spectrum tap |
| **Lyrics, Karaoke & Scripts** | 6-source concurrent lyrics waterfall (**LRCLIB**, **SimpMusic**, **BetterLyrics**, **KuGou**, **YouTube Music**, local `.lrc`/`.ttml`) · **TTML syllable/word & duet parser** · Leak-proof sequential per-word karaoke sweep · **Instant offline 6-script transliteration** (বাংলা, हिन्दी, اردو RTL, 日本語, 한국어, Cyrillic) · Line-by-line translation (MyMemory) · Synced timing offset (`±5 s`) · Full English & বাংলা UI + RTL mirroring |
| **Cinema, Posters & Sonic DNA** | **10-Foot Living Cinema Mode** with auto-hiding HUD across Android, Desktop & Web · **4-Style Lyrics Poster PNG Studio** (`Artwork`/`Liquid Glass`, `Colour`, `Light`/`Editorial`, `Vinyl`) · **Zero-Cloud Sonic DNA** listening archetype, circadian histogram, diversity & loyalty analytics entirely on device |
| **Library, Offline & Portability** | On-device Room database · Local phone music (MediaStore + SAF folders) · Offline downloads with Wi-Fi guard, storage cap (`2–25 GB` oldest-first eviction), auto-download likes & tagged `.opus`/`.m4a` + `.lrc` export · Playlist import (YouTube, public Spotify, M3U, CSV) · Cross-platform versioned JSON backup & restore · ListenBrainz & Last.fm scrobbling · **Sitara Connect** zero-cloud LAN remote (6-digit PIN) · Android Auto · Glance Home Widget · QR sharing |

---

## Architecture

Pure Kotlin domain, source, lyrics, search, and cache modules (`:core:*`, `:source:*`) plus the fat-LTO Rust acceleration core (`rust/sitara-core`) power **Android** (`:app`), **Desktop** (`:desktop`), and **Web Studio PWA** (`site/studio/`) cleanly in lockstep.

```mermaid
graph TD
    app[":app (Android · AGSL · Media3)"]
    desktop[":desktop (macOS · Windows · Linux · SkSL)"]
    web["site/studio (WebGL2 PWA · shared.js · glass.css)"]
    rust["rust/sitara-core (C-ABI + 194KB WASM)"]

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
        model[":core:model (SignalPath · SonicDna · Lyrics)"]
    end

    subgraph Sources
        api[":source:api"]
        youtube[":source:youtube"]
        lyrics[":source:lyrics (TTML · LRCLIB · SimpMusic · BetterLyrics · KuGou · Transliterator)"]
        scrobble[":source:scrobble"]
        spotify[":source:spotify"]
        fake[":source:fake"]
    end

    app --> home & search & library & player & settings
    app --> coreplayer & data & youtube & lyrics & scrobble & spotify & common
    desktop --> model & common & api & youtube & lyrics & scrobble & spotify & fake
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
- **Android (8.0+ / API 26+):** Download `sitara-vX.Y.Z.apk` and `SHA256SUMS` from [Releases](https://github.com/muhib-karim/sitara/releases) (or track via Obtainium: `https://github.com/muhib-karim/sitara`).
- **Desktop (macOS, Windows, Linux):** Download native installers (`.dmg`, `.msi`, `.deb`) or the portable JAR from [Releases](https://github.com/muhib-karim/sitara/releases).

## Build from source

Requires **JDK 21** and **Gradle 9.8.1** (plus Android SDK 37 for `:app`; Rust + `wasm-pack` for rebuilding `rust/sitara-core`).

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
(cd rust/sitara-core && wasm-pack build --target web --release --out-dir ../../site/studio/pkg -- --features wasm)

# Full verification suite
gradle test --continue
gradle :app:verifyRoborazziDebug
node rust/sitara-core/bench/bench_parity.mjs
```

## Contributing & Licence

Contributions of code, translations, and design craft are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md), [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md), and [SECURITY.md](SECURITY.md).

Sitara is free, open-source software released under the [GNU General Public License v3.0](LICENSE). Sitara is not affiliated with, endorsed by, or connected to YouTube, Google, Spotify, or Apple. All trademarks belong to their respective owners.

<div align="center">
<br>
<img src="docs/assets/icon.svg" alt="Sitara Star and Orbit mark" width="56">
<br>
<sub>সিতারা · ستارہ · star</sub>
</div>
