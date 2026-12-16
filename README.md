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
[v4.0 NOVA Report](docs/reports/REPORT_v400.md) ·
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
  <img src="docs/assets/brand/poster.png" alt="Sitara Multi-Platform Architecture" width="100%">
</p>
<!-- vet-poster:end -->

## One listening craft, every platform

| Platform | Stack | Highlights |
| --- | --- | --- |
| **Android** *(Phone · Tablet · Foldable · Auto · Widget)* | Kotlin 2.4 · Jetpack Compose · Media3 1.10 · Rust JNI · AGSL & Haze | Theme Engine 4.0 (Obsidian Dark `#090A0D`, Warm Alabaster `#FAF9F7`, Luminous Starlight Gold `#F5B841`/`#9A5600`, Pure OLED, Liquid Glass/Minimal/OLED materials), API 33+ AGSL refraction & OKLCH mesh shaders, borderless inline lyrics & top-bar Cinema button, `2×2+1` Library grid, **Sitara Sing** vocal fader, **Harmonic Camelot DJ**, **Bauer Crossfeed**, **A–B Practice Loop**, 5-node Signal Path + 1-tap Pure Bypass, 4-style Lyrics Poster Studio, Zero-Cloud Sonic DNA, Automix, 10-band EQ + Spatial, Android Auto, Glance widget, full English & বাংলা UI. |
| **Desktop** *(macOS · Windows · Linux)* | Compose Multiplatform (`:desktop`) · Skiko SkSL · Rust JNI · `mpv` IPC | Native 3-pane Theme Engine 4.0 studio (`Liquid Glass` / `Studio Minimal` / `Pure OLED`), 4-node SkSL shader & Fresnel optics, embedded dock AutoMix strip, continuous Photon Signal Path conduit + 1-tap Pure Bypass, **Sitara Sing**, **Bauer Crossfeed**, **A–B Practice Loop**, **Camelot DJ**, 10-foot Cinema stage, pure-Skia Poster & Taste DNA PNG exporter, `Cmd/Ctrl+K` fuzzy command palette (`5,275×` native Rust acceleration). |
| **Web Studio PWA** *(iOS · iPadOS · Browser)* | WebGL2 `#version 300 es` · Rust SIMD128 WASM · Web Audio API | Full-bleed velvet WebGL2 ambient shader stage + film grain (`Obsidian Dark` / `Warm Alabaster Light` / `Pure OLED`), unified floating Liquid Glass dock, live `294 KB` fat-LTO Rust SIMD128 WebAssembly DSP/lyrics/search/OKLCH core (`sitara-studio-v6`, 100%-parity JS fallback), 5-node Signal Path + Pure Bypass, Web Audio **Sitara Sing** vocal cut + **Bauer Crossfeed** + **A–B Loop** + **Camelot DJ**, Dual-Deck Equal-Power AutoMix, 10-band EQ, 4-style Poster & Taste DNA Studio, 10-foot Cinema Mode, sequential per-word karaoke sweep, local FLAC/MP3/Opus/M4A + `.lrc`/`.ttml` playback, Sitara Connect LAN client. |

---

## Performance & Engineering Discipline

Sitara **v4.0 NOVA** pairs **fat-LTO Rust SIMD128 WebAssembly + native Android/Linux JNI** (`libsitara_core.so`) with an extreme **50.0% structural compaction** (`76.2%` leaner than `v3.0.0`) — engineered to surpass Apple Music, Spotify, Tidal, and BitChord in speed, acoustic fidelity, and visual craft without cloud telemetry.

| Benchmark / Metric | Baseline | Sitara v4.0 NOVA | Gain |
| --- | --- | --- | --- |
| **10,000-track Fuzzy Search** (`rust/sitara-core` WASM / JNI) | `26,130.27 µs` *(JS fuzzy)* | **`4.95 µs`** | **`5,275.1×` faster** |
| **100,000-track 2-Tier 3-Gram Search** (Linear -> WASM) | `10,673.54 µs` *(linear scan)* | **`3.05 µs`** *(JS 3-gram `5.71 µs`)* | **`3,495.0×` faster** |
| **OKLCH 48×48 Palette Extraction** (`fast_cbrt_pos` + stride) | `768.11 µs` *(JS)* | **`44.84 µs`** | **`17.1×` faster** |
| **Streaming 32×256-pt Radix-2 FFT + LUFS + Beat Flux** | `690.34 µs` *(JS)* | **`325.78 µs`** | **`2.12×` faster** |
| **Strict Production Code** (`main` `.kt/.js/.css/.html`, excl. `pkg/`) | `30,106` *(v3 `63,212`)* | **`15,054` lines** (`80` files + `5,554` Rust, `22,559` tests) | **`-50.0%`** *(`-76.2%` vs v3.0, 0 tests cut)* |
| **Web Runtime Bundle** (`glass.css` + `shared.js` + `studio/*`) | `4,464` *(v3 `14,493`)* | **`2,117` lines** + `294 KB` `.wasm` | **`-52.6%`** *(`-85.4%` vs v3.0)* |
| **Packaged Binaries** (Release APK R8 + 3 ABIs / Debug / Desktop) | — | **`7.4 MiB`** R8 APK *(`26.3 MiB` debug · `42.2 MiB` JAR)* | **Single-file install** |

- **Native JNI & WebAssembly Core (`rust/sitara-core`)**: Fat-LTO Rust targeting **Android JNI** (`arm64-v8a`, `armeabi-v7a`, `x86_64`), **Desktop Linux x64 JNI** (`libsitara_core.so`), **C-ABI** (`include/sitara_core.h`), and **SIMD128 WebAssembly** (`site/studio/pkg/sitara_core_bg.wasm`), transparently wired into JVM/Android via `SitaraNativeCore` and Web via `sitara-core-bridge.js` (`SITARA_FORCE_JS=1` bit-exact fallback).
- **Acoustic & Visual Hardening**: 36-semitone Goertzel chromagram (`Camelot 1A–12B` + BPM), 4th-order Linkwitz-Riley `190 Hz` vocal/crossfeed crossover preserving mono sub-bass, `4×` True Peak metering, O(1) track-ID maps, O(1)-delta 60fps karaoke DOM updates, zero-recomposition Compose/Skia draws, and leak-free WebGL2 lifecycles.

---

## Screenshots

<div align="center">

### Desktop (macOS · Windows · Linux) & WebGL2 Web Studio

| Desktop Liquid Glass Stage | Desktop 10-Foot Cinema Lyrics |
| :---: | :---: |
| <img src="docs/screenshots/desktop_home_stage.png" alt="Sitara Desktop 3-pane Liquid Glass stage with SkSL artwork mesh, Quick picks, and synced right-rail lyrics" width="420"> | <img src="docs/screenshots/desktop_cinema_lyrics.png" alt="Sitara Desktop 10-foot Cinema lyrics mode with SkSL aurora backdrop, duet-aligned bilingual lyrics, and orbital spectrum ring" width="420"> |

| WebGL2 Studio PWA *(Obsidian Dark)* | WebGL2 Studio *(Warm Alabaster Light)* | Web Studio 10-Foot Cinema Mode |
| :---: | :---: | :---: |
| <img src="docs/screenshots/web_studio_desktop.png" alt="Sitara v4.0 NOVA Web Studio PWA in Obsidian Dark and Starlight Gold with WebGL2 shader and sequential per-word karaoke sweep" width="280"> | <img src="docs/screenshots/web_studio_light.png" alt="Sitara v4.0 NOVA Web Studio PWA in Warm Alabaster Light with amber-gold highlights and optical glass dock" width="280"> | <img src="docs/screenshots/web_studio_cinema.png" alt="Sitara Web Studio 10-foot Cinema Mode over pure WebGL2 shader backdrop with auto-hiding HUD" width="280"> |

### Android (Phone · Tablet · Auto · Widget)

| Home | Player | Signal Path | Lyrics | Vinyl Poster | Stats & Sonic DNA | Equaliser |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_dark.png" alt="Home with mood chips, Quick picks, Listen again and Your likes over the floating glass dock" width="140"> | <img src="docs/screenshots/player_dark.png" alt="Now Playing on the AGSL artwork mesh with Signal-Path pill, inline lyrics, and borderless Liquid Glass controls" width="140"> | <img src="docs/screenshots/audio_pipeline_dark.png" alt="5-Node Audiophile Signal Path sheet with 1-tap Pure Bypass and live DSP node badges" width="140"> | <img src="docs/screenshots/lyrics_dark.png" alt="Hero lyrics on the artwork backdrop with luminous word-synced sweep and crisp distance fade" width="140"> | <img src="docs/screenshots/lyric_card_vinyl_dark.png" alt="Vinyl style 1080x1350 Lyrics Poster studio card with spun LP sleeve and ambient bloom" width="140"> | <img src="docs/screenshots/stats_dark.png" alt="Your stats with Zero-Cloud Sonic DNA archetype card, 24-hour listening histogram, and top songs" width="140"> | <img src="docs/screenshots/equaliser_dark.png" alt="Equaliser with presets, ten band faders and spatial soundstage controls" width="140"> |

| Automix | Search | Library | Palette | বাংলা | Right to left |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/automix_dark.png" alt="Now Playing during an automix blend, the readout saying Automix, 124 to 128 BPM, 8 bars" width="140"> | <img src="docs/screenshots/search_dark.png" alt="Search with recent searches and Moods &amp; genres as colour tiles" width="140"> | <img src="docs/screenshots/library_dark.png" alt="Library with Liked songs and Downloads pinned, Your stats, Recently played, and playlists" width="140"> | <img src="docs/screenshots/palette_indigo_ink_dark.png" alt="Home in the Indigo ink palette, violet accent on ink-tinted surfaces" width="140"> | <img src="docs/screenshots/library_bn_device.png" alt="The Library in Bangla on the API 34 emulator" width="140"> | <img src="docs/screenshots/album_rtl_dark.png" alt="An album page mirrored for a right-to-left language" width="140"> |

<sub>Verified post-edit by 508 Android + 201 Roborazzi visual baselines, 939 module + Desktop unit tests, 5 headless 2× Retina Skia renders, 9 Playwright Chromium WebGL2 + live WASM audits, and `gitleaks` (0 leaks). Light theme, 200% font scale, and RTL captures live in <code>docs/screenshots/</code>.</sub>

</div>

---

## Features

| Area | Capabilities |
| --- | --- |
| **Theme Engine 4.0 & GPU Shaders** | Obsidian Dark (`#090A0D`), Warm Alabaster Light (`#FAF9F7`), Pure OLED (`#000000`), and Starlight Gold (`#F5B841`/`#9A5600`) across Android, Desktop & Web · 3 Material Modes (`Liquid Glass` · `Studio Minimal` · `Pure OLED`) · API 33+ AGSL / Desktop SkSL / WebGL2 `#version 300 es` velvet shaders + OKLCH clamped artwork mesh · Floating glass dock & travelling lens · Adaptive tablet/foldable rail · WCAG AA (`>= 4.5:1`) |
| **Audiophile Signal Path, Sing & DJ** | **5-node Photon Signal Path** with continuous conduit spine & live **1-tap Pure Bypass** · **Sitara Sing** (`0–100%` Mid-Side vocal cut preserving sub-`190 Hz` mono bass via LR4 crossover) · **Harmonic Camelot DJ** (`1A–12B` Goertzel chromagram + BPM + `SmartQueueDj`) · **Bauer Crossfeed** (`Off`/`Natural`/`Studio`/`Open-back`) · **A–B Practice Loop** · 10-band EQ (`±12 dB`) + preamp + `4×` True Peak limiter + `-14 LUFS` · Spatial Soundstage + Automix (`4/8/16` bars) + speed/pitch |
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
    rust["rust/sitara-core (JNI + C-ABI + 294KB SIMD128 WASM)"]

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
