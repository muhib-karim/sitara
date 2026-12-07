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
| **Android** (Phone, Tablet, Foldable, Auto, Widget) | Kotlin 2.4 · Jetpack Compose · Media3 · Haze Glass | Floating glass pill dock on phones, adaptive left glass rail on tablets/foldables/ChromeOS, living ambient orbital canvas, harmonic waveform scrubber, Automix beat-matching, 10-band EQ + spatial soundstage, tagged offline exports, Android Auto, Glance home widget, English & বাংলা. |
| **Desktop** (macOS, Windows, Linux) | Compose Multiplatform Desktop (`:desktop`) · Skiko GPU | Native 3-pane studio layout, full-screen cinema lyrics stage, `Cmd/Ctrl+K` fuzzy command palette, shared YouTube Music / LRCLIB / KuGou / offline transliteration engines, 10-band EQ console, live orbital spectrum visualizer, JSON backup compatibility with Android. |
| **Web Studio** (iOS, iPadOS, Browser PWA) | Zero-bloat Web Audio API DSP · Installable PWA | Real 10-band `BiquadFilterNode` EQ + compressor limiter, 60 fps `AnalyserNode` orbital visualizer, drag-and-drop local FLAC/MP3/Opus/M4A + `.lrc` playback, live LRCLIB synced lyrics + 6-script offline transliteration, built-in showcase synth tracks, Sitara Connect LAN remote client. |

## What's new in Sitara 2.0

- **True Multi-Platform Suite**: Native **Sitara Desktop** (`:desktop` Compose Multiplatform for macOS `.dmg`, Windows `.msi`, Linux `.deb` & portable JAR) and installable **Sitara Web Studio PWA** (`site/studio/`), sharing Sitara's core models, YouTube Music / lyrics / scrobble / Spotify engines, backup format, and Star & Orbit visual system.
- **Star & Orbit v2 Brand Identity**: Unified hyperbolic split four-point star and precision orbit icon across Android adaptive/monochrome layers, Desktop app icons, Web favicon, GitHub banner, and architecture poster.
- **Living Ambient Orbital Canvas & Harmonic Waveform Scrubber**: GPU-cached radial artwork aurora blooms, concentric orbital hairlines, and a 48-bar tactile harmonic waveform scrubber with floating time pill and full TalkBack/RTL parity.
- **Word-by-Word Karaoke Sweep & Offline 6-Script Transliteration**: Active word-synced lines sweep fluidly word by word via `LyricsCursor.sweep`; an instant, zero-network transliteration engine (`LyricsTransliterator`) converts **Bangla (বাংলা)**, **Hindi (हिन्दी)**, **Urdu (اردو)**, **Japanese (日本語)**, **Korean (한국어)**, and **Cyrillic** into singable Romanized lyrics on device in under a millisecond.
- **Adaptive Tablet, Foldable & Landscape Rail**: Screens `>= 600 dp` automatically switch to a floating glass left navigation rail, centered stage, and corner mini-player pill while phones keep the continuous glass pill dock.
- **Studio Audio DSP & Speed Layer**:
  - **Multi-Slot Predictive Stream Prefetch & Single-Flight Catalogue Cache** (`PrefetchingStreamResolver`, `InstantCatalogueCache`) with live `ResolverHealthTracker` telemetry for near-instant track transitions and 0 ms revisits.
  - **Mid/Side Spatial Soundstage** (`SpatialSoundstage`) with 120 Hz bass mono-lock, Fletcher-Munson low-volume warmth, and true-peak soft-knee analog limiting.
  - **Zero-Permission 24-Band PCM FFT Spectrum Tap** (`AudioSpectrumTap`) tapping audio frames directly with zero `RECORD_AUDIO` permission.
  - **Smart Queue DJ** (`SmartQueueDj`) ordering upcoming tracks by harmonic half/double-time and BPM continuity.
  - **Sitara Connect (LAN Remote Control)** (`SitaraConnectServer`): zero-cloud local Wi-Fi remote server with constant-time 6-digit PIN auth and an embedded responsive Star & Orbit web controller.
  - **Sub-Millisecond Fuzzy Search** (`FuzzySearch`): Unicode NFD-normalized multi-field weighted ranking powering instant local library search and Desktop `Cmd+K`.

## Screenshots

<div align="center">

| Home | Player | Lyrics | Search | Library | Stats | Equaliser |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_dark.png" alt="Home with mood chips, Quick picks, Listen again and Your likes over the floating glass dock" width="160"> | <img src="docs/screenshots/player_dark.png" alt="Now Playing on the blurred cover: artwork, title, round glass buttons, thick scrubber and controls" width="160"> | <img src="docs/screenshots/lyrics_dark.png" alt="Hero lyrics on the blurred cover: the sung line in white, the others dimmed and blurred, under a compact header" width="160"> | <img src="docs/screenshots/search_dark.png" alt="Search with recent searches and Moods &amp; genres as colour tiles" width="160"> | <img src="docs/screenshots/library_dark.png" alt="Library with Liked songs and Downloads pinned, Your stats, Recently played, kind chips, the order and a grid of playlists" width="160"> | <img src="docs/screenshots/stats_dark.png" alt="Your stats: this week's time listened and plays, a chart of the hours you listen in, and your top songs" width="160"> | <img src="docs/screenshots/equaliser_dark.png" alt="Equaliser with presets, ten band faders and their gains" width="160"> |

| Automix | Share | Preview | Palette | বাংলা | Right to left |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/automix_dark.png" alt="Now Playing during an automix blend, the readout saying Automix, 124 to 128 BPM, 8 bars" width="160"> | <img src="docs/screenshots/share_dark.png" alt="The share sheet with an album's QR code, its link, Send link and Share QR image" width="160"> | <img src="docs/screenshots/preview_dark.png" alt="A long-press preview of an album: cover, name, Play, Shuffle, Save, Open, Share and its first songs" width="160"> | <img src="docs/screenshots/palette_indigo_ink_dark.png" alt="Home in the Indigo ink palette, violet accent on ink-tinted surfaces" width="160"> | <img src="docs/screenshots/library_bn_device.png" alt="The Library in Bangla on the API 34 emulator" width="160"> | <img src="docs/screenshots/album_rtl_dark.png" alt="An album page mirrored for a right-to-left language" width="160"> |

<sub>Recorded by automated Roborazzi screenshot verification and the API 34 emulator workflow. Light theme, 200% font scale, and accessibility captures live in <code>docs/screenshots/</code>.</sub>

</div>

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
