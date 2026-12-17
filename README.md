<div align="center">

<img src="docs/assets/brand/banner.png" alt="Sitara v6.0: Reference sound across every screen." width="100%">

<!-- vet-brand-kit:start -->
<p align="center">
  <img src="docs/assets/brand/logo.svg" alt="Sitara v6.0 flat acoustic split-orbital mark" width="76" height="76">
</p>

<p align="center">
  <a href="https://muhib-karim.github.io/sitara/"><img src="docs/assets/brand/btn-site.svg" alt="Live Showcase"></a>
  <a href="https://muhib-karim.github.io/sitara/studio/"><img src="docs/assets/brand/btn-studio.svg" alt="Launch Web Studio"></a>
  <a href="#install"><img src="docs/assets/brand/btn-quickstart.svg" alt="Install v6.0"></a>
  <a href="#features"><img src="docs/assets/brand/btn-features.svg" alt="Features"></a>
</p>
<!-- vet-brand-kit:end -->

[![CI](https://img.shields.io/github/actions/workflow/status/muhib-karim/sitara/ci.yml?branch=main&label=CI&logo=githubactions&logoColor=white&style=flat-square)](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml)
[![End-User UX](https://img.shields.io/github/actions/workflow/status/muhib-karim/sitara/end-user-agents.yml?branch=main&label=UX%20Agents&logo=githubactions&logoColor=white&style=flat-square)](https://github.com/muhib-karim/sitara/actions/workflows/end-user-agents.yml)
[![Release](https://img.shields.io/github/v/release/muhib-karim/sitara?style=flat-square&color=F5B841)](https://github.com/muhib-karim/sitara/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-F5B841?style=flat-square)](LICENSE)
[![Platforms](https://img.shields.io/badge/platforms-Android%20%C2%B7%20TV%20%C2%B7%20Desktop%20%C2%B7%20Web%20%C2%B7%20Smart%20TV-08080A?style=flat-square)](https://muhib-karim.github.io/sitara/)
[![Kotlin 2.4](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Rust + WASM](https://img.shields.io/badge/Rust-SIMD128%20WASM%20%2B%20JNI-DEA584?style=flat-square&logo=rust&logoColor=white)](rust/sitara-core)
[![Compose](https://img.shields.io/badge/Compose-Android%20%C2%B7%20TV%20%C2%B7%20Desktop-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://www.jetbrains.com/compose-multiplatform/)
[![Media3](https://img.shields.io/badge/Media3-1.10-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/media/media3)
[![Buy Me a Coffee](https://img.shields.io/badge/Buy%20Me%20a%20Coffee-Support-FFDD00?style=flat-square&logo=buymeacoffee&logoColor=071222&labelColor=0B192E)](https://buymeacoffee.com/muhib.karim)

**An open-source, seven-surface music studio for Android Phone/Tablet/Auto, Android TV Leanback, Desktop (macOS, Windows, Linux + Big-Picture TV), WebGL2 Web Studio PWA, and Smart TV Web (`site/tv/`) — crafted in Carbon Studio & Archival Gallery Paper with a fat-LTO Rust SIMD128/JNI acoustic engine.**

[Homepage](https://muhib-karim.github.io/sitara/) ·
[Web Studio PWA](https://muhib-karim.github.io/sitara/studio/) ·
[Smart TV Web App](https://muhib-karim.github.io/sitara/tv/) ·
[v6.0 Architecture Report](docs/reports/REPORT_v600.md) ·
[Releases](https://github.com/muhib-karim/sitara/releases) ·
[Architecture](docs/ARCHITECTURE.md) ·
[Design Spec](docs/design/DESIGN_SPEC.md) ·
[Feature Parity](docs/plan/PARITY.md) ·
[Project Brain](docs/PROJECT_BRAIN.md) ·
[Changelog](CHANGELOG.md) ·
[Support Sitara](https://buymeacoffee.com/muhib.karim)

</div>

---

<!-- vet-poster:start -->
<p align="center">
  <img src="docs/assets/brand/poster.png" alt="Sitara v6.0 Multi-Platform Architecture Poster" width="100%">
</p>
<!-- vet-poster:end -->

## Seven surfaces, one acoustic core

| Surface | Stack | Highlights |
| --- | --- | --- |
| **Android Phone · Tablet · Foldable · Auto · Widget** | Kotlin 2.4 · Jetpack Compose · Media3 1.10 · Rust JNI · AGSL | **Carbon Studio** (`#08080A` canvas, `#111114` surfaces, `0.5dp` hairlines, flat ivory mark, Starlight Gold `#F5B841` focus) & **Archival Gallery Paper** (`#F6F5F2` light), API 33+ AGSL refraction, adaptive tablet navigation rail + compact shelf spacing above the floating bottom-right MiniPlayer, **USB DAC / Wired / LDAC** hardware route readout, **AutoEQ**, **SponsorBlock**, **3 Art Modes** (`Sleeve`, `Full-Bleed`, `Vinyl`), **Sitara Sing**, **Camelot DJ**, **Bauer Crossfeed**, **A–B Practice Loop**, Signal Path + Pure Bypass, Poster Studio, Sonic DNA, Android Auto, Glance widget, full English & বাংলা UI. |
| **Android TV Leanback** | Compose UI · `SitaraTvActivity` & `SitaraTvShell` | Native `1920x1080` D-Pad spatial focus engine (`TvFocusRing`), featured hero stage (`tv_home_dark.png`), crisp un-dimmed carousels, Search/Library/Connect rail views, and living-room 10-foot Cinema Lyrics stage (`tv_cinema_dark.png`). |
| **Desktop & Big-Picture TV Mode** *(macOS · Windows · Linux)* | Compose Multiplatform (`:desktop`) · Skiko SkSL · Rust JNI · `mpv` IPC | Native 3-pane workstation (`macOS` / `Windows` pipe + `mpv` JSON-IPC + fallback), **Big-Picture TV Mode** (`DesktopTvMode` / `desktop_tv_bigpicture.png`), SkSL ambient mesh shaders, **EqualizerStage** (`5x2` AutoEQ grid + response curve + 10 faders + Crossfeed + A–B Loop + Sleep Timer), **Discord Rich Presence** (`DesktopDiscordRpc`), **SponsorBlock**, Photon Signal Path + 1-tap Pure Bypass, pure-Skia Poster & Taste DNA exporter, `Cmd/Ctrl+K` native Rust JNI command palette (`490,165.4x` 100k speedup). |
| **Web Studio PWA & Smart TV Web** *(Browser · iOS · iPadOS · Smart TVs)* | WebGL2 `#version 300 es` · `308 KB` Rust SIMD128 WASM · Web Audio API | Zero-install PWA (`site/studio/` `sitara-studio-v10`) with DOM-aligned EQ curve & faders (`<= 0.75 CSS px`), pre-warmed `WasmLibraryIndex`, **WasmStudioDspChain**, **SponsorBlock** scrubber markers, multi-tab `BroadcastChannel` LAN Jam v2 + Sitara Connect LAN client, Dual-Deck AutoMix, sequential per-word karaoke sweep, Poster Studio, plus dedicated **`site/tv/`** (`1920x1080` D-Pad & Gamepad TV Web App with Bangla + Light/Dark switchers, `ArrowRight`/`Enter`/`Escape` transitions, and WebGL2 Cinema stage). |

---

## Performance & Competitive Advantage

Sitara **v6.0.0** focuses on three-surface TV reach (Android TV Leanback, Desktop Big-Picture TV, and Smart TV Web), a zero-install WebGL2 + SIMD128 WASM Studio PWA (also installable on iOS/iPadOS Safari while native iOS `.ipa` arrives in `v7.0.0`), Photon DSP transparency, zero-cloud privacy, and native Rust SIMD128/JNI performance alongside **BitChord, Metrolist, Meld, Spotify, Tidal, and Apple Music**:

| Capability | Sitara v6.0.0 | BitChord | Metrolist | Meld | Spotify / Apple / Tidal |
| --- | :---: | :---: | :---: | :---: | :---: |
| **Platform & TV Reach** | **Phone · Tablet · Android TV · Desktop · Big-Picture TV · WebGL2 PWA (iOS/iPadOS Safari) · Smart TV Web** *(native `.ipa` next)* | Android · Android TV *(GPL-3.0)* | Android · iOS (`.ipa`) · Desktop *(GPL-3.0)* | Android · iOS (`.ipa`) · Desktop *(GPL-3.0)* | Closed native & TV apps *(no open PWA)* |
| **DSP Transparency & Pure Bypass** | **Photon Signal Path + -14 LUFS + 1-tap Pure Bypass** | ~ | — | — | Opaque / OS dependent |
| **AutoEQ + 10-Band + Crossfeed + Sing** | **All 4 built-in** *(LR4 190 Hz + Bauer bs2b)* | 10-band EQ only | System EQ | Custom EQ | Fixed presets / closed codecs |
| **SponsorBlock Audio Segment Skip** | **Y** *(SHA-256 privacy prefix + scrubber markers)* | ~ | ~ | ~ | — |
| **Offline 6-Script Karaoke & TTML** | **বাংলা · हिन्दी · اردو RTL · 日本語 · 한국어 · Кириллица** | ~ | Partial | — | Closed / account-locked |
| **Harmonic Camelot DJ & A–B Practice Loop** | **Goertzel 1A–12B + BPM + A–B bounds** | — | — | — | — *(cloud-only mix)* |
| **Zero-Cloud Library, Stats & Taste DNA** | **Schema v2 JSON + Local files + `.opus`/`.m4a` export** | Backup only | Backup only | Backup only | Cloud lock-in & telemetry |
| **100k Track Search Engine Speedup** | **`1.82 µs` JNI (`490,165.4x`) · `4.17 µs` WASM (`2,513.12x`)** | JVM scan | JVM scan | JVM scan | Remote cloud round-trip |

| Verified Cloud Benchmark (`sitara-v6-desktop-web`) | Baseline | Sitara v6.0.0 | Gain |
| --- | --- | --- | --- |
| **100,000-track OpenJDK 21 JNI Search** (`SitaraNativeCore` + Linux `.so`) | `891,365.84 µs` *(JVM `FuzzySearch`)* | **`1.82 µs`** *(vs JVM `contains` `17,635.40 µs`)* | **`490,165.4x` faster** |
| **10,000-track Rust WASM Fuzzy Search** (`wasm-node`) | `25,113.35 µs` *(unindexed JS)* | **`4.41 µs`** *(vs legacy `1,129.44 µs`)* | **`5,693.85x` faster** |
| **100,000-track 2-Tier 3-Gram Search** (`wasm-node` SIMD128) | `10,486.59 µs` *(linear scan)* | **`4.17 µs`** *(JS 3-gram `8.06 µs`)* | **`2,513.12x` faster** |
| **OKLCH 48x48 Palette Extraction** (`wasm-node` vs pure JS) | `673.93 µs` *(JS)* | **`69.24 µs`** | **`9.73x` faster** |
| **Streaming 32x256-pt Radix-2 FFT + LUFS + Beat** (`wasm-node`) | `678.62 µs` *(JS)* | **`330.57 µs`** | **`2.05x` faster** |
| **Offline 6-Script Bangla Transliteration** (`wasm-node` vs pure JS) | `2.62 µs` *(JS)* | **`2.00 µs / line`** | Zero allocations |
| **Strict Production & Test Footprint** | `27,060` `main` `.kt/.js/.css/.html` (`89` files) | `+ 7,301` Rust lines (`10` files) | **`23,531`** Kotlin test lines (`169` files) |
| **Packaged Release Binaries** (Colab-built & verified) | **`6.4 MiB`** R8 APK (`6,679,497 B`, 3 ABIs) | **`42.6 MiB`** JAR (`44,627,768 B`) | **`58.6 MiB`** DEB (`61,473,444 B`) + `308 KB` WASM |

- **Native JNI & WebAssembly Core (`rust/sitara-core`)**: Fat-LTO Rust targeting **Android JNI** (`arm64-v8a`, `armeabi-v7a`, `x86_64`), **Desktop JNI** (`Linux x86_64`, `Windows x86_64` `sitara_core.dll`, macOS build target), **C-ABI** (`include/sitara_core.h`), and **`308,443 B` Binaryen v122 `-O4` SIMD128 WebAssembly** (`site/studio/pkg/sitara_core_bg.wasm`), wired seamlessly into JVM/Android (`SitaraNativeCore`) and Web (`sitara-core-bridge.js` with `SITARA_FORCE_JS=1` bit-exact fallback).

---

## Screenshots

<div align="center">

### Living Room TV & Adaptive Large Screens

| Android TV Leanback Home | Android TV Cinema Lyrics | Desktop Big-Picture TV Mode | Smart TV 10-Foot Web App | Tablet Adaptive Home |
| :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/tv_home_dark.png" alt="Sitara v6.0 Android TV Leanback home with hero stage and un-dimmed carousels" width="180"> | <img src="docs/screenshots/tv_cinema_dark.png" alt="Sitara v6.0 Android TV 10-foot Cinema Lyrics stage" width="180"> | <img src="docs/screenshots/desktop_tv_bigpicture.png" alt="Sitara v6.0 Desktop Big-Picture TV mode" width="180"> | <img src="docs/screenshots/tv_web_home_1080p.png" alt="Sitara v6.0 Smart TV 10-foot Web App (site/tv)" width="180"> | <img src="docs/screenshots/tablet_home_dark.png" alt="Sitara v6.0 adaptive Android Tablet layout with navigation rail and floating mini-player" width="180"> |

### Desktop (macOS · Windows · Linux) & WebGL2 Web Studio

| Desktop Carbon Studio Stage | Desktop 10-Foot Cinema Lyrics | Desktop AutoEQ & 10-Band Equalizer |
| :---: | :---: | :---: |
| <img src="docs/screenshots/desktop_home_stage.png" alt="Sitara v6.0 Desktop 3-pane Carbon Studio workstation with synced right-rail lyrics" width="280"> | <img src="docs/screenshots/desktop_cinema_lyrics.png" alt="Sitara v6.0 Desktop Cinema lyrics mode with sequential word sweep" width="280"> | <img src="docs/screenshots/desktop_equalizer.png" alt="Sitara v6.0 Desktop Equalizer with AutoEQ targets, Bézier response curve, and 10 faders" width="280"> |

| WebGL2 Studio PWA *(Carbon Dark)* | WebGL2 Studio *(Archival Paper Light)* | Web Studio 10-Foot Cinema Mode |
| :---: | :---: | :---: |
| <img src="docs/screenshots/web_studio_desktop.png" alt="Sitara v6.0 Web Studio PWA in Carbon Dark with WebGL2 shader and karaoke sweep" width="280"> | <img src="docs/screenshots/web_studio_light.png" alt="Sitara v6.0 Web Studio PWA in Archival Gallery Paper light mode with WCAG AA contrast" width="280"> | <img src="docs/screenshots/web_studio_cinema.png" alt="Sitara v6.0 Web Studio 10-foot Cinema Mode over WebGL2 backdrop" width="280"> |

### Android (Phone · Auto · Widget)

| Home | Player | Signal Path | Lyrics | Vinyl Poster | Stats & Sonic DNA | Equalizer |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_dark.png" alt="Home in Carbon Dark with editorial photography covers over floating dock" width="140"> | <img src="docs/screenshots/player_dark.png" alt="Now Playing on AGSL mesh with Signal-Path pill and crisp transport controls" width="140"> | <img src="docs/screenshots/audio_pipeline_dark.png" alt="5-Node Audiophile Signal Path sheet with Pure Bypass" width="140"> | <img src="docs/screenshots/lyrics_dark.png" alt="Synced lyrics stage with clean top framing and word sweep" width="140"> | <img src="docs/screenshots/lyric_card_vinyl_dark.png" alt="Vinyl style 1080x1350 Lyrics Poster studio card" width="140"> | <img src="docs/screenshots/stats_dark.png" alt="Your stats with Zero-Cloud Sonic DNA archetype and 24-hour histogram" width="140"> | <img src="docs/screenshots/equaliser_dark.png" alt="Equalizer with AutoEQ headphone profiles, response curve, and 10 faders" width="140"> |

| Automix | Search | Library | Palette | বাংলা | Right to left |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/automix_dark.png" alt="Now Playing during an automix blend" width="140"> | <img src="docs/screenshots/search_dark.png" alt="Search with recent searches and Moods &amp; genres" width="140"> | <img src="docs/screenshots/library_dark.png" alt="Library with Liked songs, Downloads, Stats, On this phone, and playlists" width="140"> | <img src="docs/screenshots/palette_indigo_ink_dark.png" alt="Appearance palette customization" width="140"> | <img src="docs/screenshots/library_bn_device.png" alt="Library localized in Bangla" width="140"> | <img src="docs/screenshots/album_rtl_dark.png" alt="Right-to-left album layout" width="140"> |

<sub>Verified across `1,484/1,484` Kotlin/Gradle tests (`946` module + `23` Desktop + `515` Android `:app`), `204` Roborazzi baselines, `7` Desktop `2880x1800` Retina renders, `5` Playwright Chromium WebGL2/WASM + Smart TV audits (`errors=0`, `fails=0`, `0px` overflows), autonomous cloud end-user UX testing (`9/9` surfaces · `16/16` personas · `87/87` journeys · `0` findings), OpenJDK 21 live `JniProbe`, Node v22 `PARITY_OK`, and **32/32 Visual QA PASS (`0 POLISH · 0 FAIL`)**. Full details in [REPORT_v600.md](docs/reports/REPORT_v600.md).</sub>

</div>

---

## Features

| Area | Capabilities |
| --- | --- |
| **Carbon Studio & GPU Shaders** | Carbon Dark (`#08080A` / `#111114`), Archival Gallery Paper (`#F6F5F2` / `#FFFFFF`), Pure OLED (`#000000`), and Starlight Gold (`#F5B841` / `#874B00`) across all 7 surfaces · `10` deterministic `512x512` photographic showcase sleeves · API 33+ AGSL / Desktop SkSL / WebGL2 `#version 300 es` velvet shaders + OKLCH clamped artwork mesh · Floating glass dock, adaptive tablet rail, Android TV Leanback, Desktop Big-Picture TV, & Smart TV `site/tv/` · Verified WCAG AA contrast (`>= 4.5:1`) |
| **Audiophile Signal Path, AutoEQ & DSP** | **5-node Photon Signal Path** with live **1-tap Pure Bypass** · **AutoEQ headphone compensation** (`Harman Reference`, `AirPods Pro 2`, `Sony WH-1000XM5`, `HD 600`/`650`, `Blessing 3`, `Sundara`, etc.) · **USB DAC** / Wired / LDAC hardware route badge · **Sitara Sing** (`0–100%` Mid-Side vocal cut preserving sub-`190 Hz` mono bass via LR4 crossover) · **Harmonic Camelot DJ** (`1A–12B` Goertzel chromagram + BPM + `SmartQueueDj`) · **Bauer Crossfeed** · **A–B Practice Loop** · 10-band EQ (`±12 dB`) + preamp + `-14 LUFS` + Spatial + Automix |
| **Lyrics, Karaoke, SponsorBlock & Scripts** | 6-source concurrent lyrics waterfall (**LRCLIB**, **SimpMusic**, **BetterLyrics**, **KuGou**, **YouTube Music**, local `.lrc`/`.ttml`) · **TTML syllable/word & duet parser** · Guarded sequential per-word karaoke sweep · **Instant offline 6-script transliteration** (বাংলা, हिन्दी, اردو RTL, 日本語, 한국어, Кириллица) · **SponsorBlock** SHA-256 prefix skip + scrubber markers · Line-by-line translation (MyMemory) · Synced timing offset (`±5 s`) · Full English & বাংলা UI + RTL mirroring |
| **Cinema, Posters, Jam & Sonic DNA** | **10-Foot Living Cinema Mode** (`Android`, `Android TV`, `Desktop`, `Web Studio`, `site/tv/`) with 3 art modes (`Sleeve`, `Full-Bleed`, `Vinyl`) · **4-Style Lyrics Poster PNG Studio** · **Zero-Cloud Sonic DNA** archetype, circadian histogram, diversity & loyalty analytics · **Sitara Connect LAN Remote v2** (6-digit PIN) & Web Studio `BroadcastChannel` LAN Jam v2 · Desktop **Discord Rich Presence** (`DesktopDiscordRpc`) |
| **Library, Offline & Portability** | On-device Room database · Local phone music (MediaStore + SAF folders) · Offline downloads with Wi-Fi guard, storage cap (`2–25 GB`) & tagged `.opus`/`.m4a` + `.lrc` export · Playlist import across YouTube, Spotify Track/Playlist, M3U, PLS, XSPF & CSV · Schema v2 JSON backup & restore · ListenBrainz & Last.fm scrobbling · Android Auto · Glance Home Widget · QR sharing |

---

## Architecture

Pure Kotlin domain, source, lyrics, search, and cache modules (`:core:*`, `:source:*`) plus the fat-LTO Rust acceleration core (`rust/sitara-core`) power **Android Phone/Tablet/TV** (`:app`), **Desktop & Big-Picture TV** (`:desktop`), **Web Studio PWA** (`site/studio/`), and **Smart TV Web** (`site/tv/`) cleanly in lockstep.

```mermaid
graph TD
    app[":app (Android Phone · Tablet · Auto · Android TV Leanback)"]
    desktop[":desktop (macOS · Windows · Linux · Big-Picture TV)"]
    web["site/studio & site/tv (WebGL2 PWA · 10-Foot Smart TV Web)"]
    rust["rust/sitara-core (JNI + C-ABI + 308KB SIMD128 WASM)"]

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

- **Web Studio PWA (any browser / mobile):** Open [muhib-karim.github.io/sitara/studio/](https://muhib-karim.github.io/sitara/studio/) and choose **Install App** / **Add to Home Screen**.
- **Smart TV 10-Foot Web App (TV browsers / consoles):** Open [muhib-karim.github.io/sitara/tv/](https://muhib-karim.github.io/sitara/tv/) with full D-Pad and Gamepad support.
- **Android & Android TV (8.0+ / API 26+):** Download `sitara-v6.0.0.apk` and `SHA256SUMS` from [Releases](https://github.com/muhib-karim/sitara/releases) (or track via Obtainium: `https://github.com/muhib-karim/sitara`).
- **Desktop (macOS, Windows, Linux):** Download Linux `.deb` (`sitara_6.0.0_amd64.deb`), portable `Sitara-linux-x64-6.0.0.jar`, prebuilt native JNI/C-ABI archive (`sitara-core-native-v6.0.0.tar.gz`), or SIMD128 WASM package (`sitara-core-wasm-v6.0.0.tar.gz`) from [Releases](https://github.com/muhib-karim/sitara/releases).

## Build from source

Requires **JDK 21** and **Gradle 9.8.1** (plus Android SDK 37 for `:app`; Rust + `wasm-pack` + Binaryen v122+ for rebuilding `rust/sitara-core`).

```sh
git clone https://github.com/muhib-karim/sitara.git
cd sitara

# Android & Android TV APK (debug / release)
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

## Support Sitara

Sitara is free and open-source under GPL-3.0 with zero ads, accounts, or telemetry. If Sitara improves your daily listening across Android, TV, Desktop, or Web, you can support ongoing development on **[Buy Me a Coffee](https://buymeacoffee.com/muhib.karim)**:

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
