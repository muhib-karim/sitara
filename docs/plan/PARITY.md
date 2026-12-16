# Feature parity

How Sitara compares with the four apps it is measured against, updated with every release. Competitor columns come from their public documentation and release notes; **Y** = has it, **~** = partial or depends on version or setup, **—** = not offered, **?** = not documented. Each Sitara entry names the release that shipped it.

Last updated: **v4.0 NOVA** (following `v3.0.0` tagged at `44fd534` on `main`). Theme Engine 4.0 (Obsidian Dark `#090A0D`, Warm Alabaster `#FAF9F7`, Pure OLED, Starlight Gold `#F5B841`/`#9A5600`, 3 Material Modes, OKLCH meshes), **Sitara Sing** vocal cut (`190 Hz` LR4), **Harmonic Camelot DJ** (`1A–12B`), **Bauer Crossfeed**, **A–B Practice Loop**, compiled Rust SIMD128 WASM + native Android/Desktop JNI (`libsitara_core.so`), and every multi-platform capability are in; rows that permitted access cannot reach say **not supported**.

| Capability | BitChord | Metrolist | Meld | ReVanced | Sitara |
|---|:---:|:---:|:---:|:---:|---|
| Search, home and catalogue browsing | Y | Y | Y | Y | v0.2.0 search, v0.5.0 Home; YouTube Music's own Home with mood chips in v0.9.2 (signed out, so no personal mixes); recent searches, suggestions and Moods & genres pages in v0.9.3 |
| Library as a grid or list, with orders and filters | ? | ? | ? | ? | v0.9.3 (orders by plays come from the history kept on the phone) |
| Play from a pasted YouTube / YouTube Music link | ? | ? | ? | ? | v0.2.0 |
| Artist, album and playlist pages | Y | Y | Y | Y | v0.3.0 |
| Song info (album, source, format, size, plays, last played) | ? | ? | ? | ? | 1.0.0 (one sheet from the song menu: service or "On this phone", the format last seen for the stream, downloaded size only when the file is complete, plays and last played from the on-phone history; unknown facts are omitted) |
| Radio and autoplay | Y | Y | Y | Y | v0.3.0 |
| Ad-free listening | Y | Y | Y | Y | v0.2.0 |
| Background playback and system media controls | Y | Y | Y | Y | v0.5.0 |
| Queue restored after the app is killed | ? | ? | ? | ? | v0.5.0 |
| Likes, playlists and history on the device | Y | Y | Y | Y | v0.4.0; plays counted after 30 s heard, kept with the time listened, Pause and Clear history in v0.9.5 |
| Listening stats (top songs, artists, time listened) & Sonic DNA | ? | Y | ? | ? | v0.9.5 stats (week/month/year/all time, on device only); Zero-Cloud **Sonic DNA** listening archetypes, circadian histogram & top loyalty card in **v3.0.0** (Android, Desktop, Web Studio) |
| Queue reorder, play next, remove | Y | Y | Y | Y | v0.4.0; Undo, swipe to remove, haptic reorder, Save as playlist and radio's own section in v0.9.4; shuffle remaining and remove duplicates, with an Undo that restores order and position, in 1.0.0 |
| Offline downloads | Y | Y | Y | ~ | v0.6.0; storage cap with oldest-first eviction, a kept current song and no deletion when off; opt-in download of liked songs (backfill on enable, later likes download themselves, unlike keeps the file) in 1.0.0 |
| Synced lyrics | Y | Y | Y | Y | v0.5.0 (LRCLIB); YouTube Music's plain lyrics as a second source in v0.9.9 |
| Loudness normalisation | — | Y | Y | — | v0.6.0 |
| Crossfade | Y | Y | Y | — | v0.6.0 |
| Real artwork in the app, artwork-coloured player | Y | ~ | ~ | Y | v0.7.0; lock screen and notification since v0.5.0; artwork colours across the whole app in v0.9.4 |
| Like, shuffle and repeat on the notification and lock screen | ? | ? | ? | ? | v0.9.4 (not yet checked on a phone) |
| Lyrics manual scroll with return to current line | ? | ? | ? | ? | v0.7.0 |
| Gapless playback | Y | ~ | ~ | ? | v0.8.0 (next stream looked up ahead; not yet checked on a phone) |
| Speed and independent pitch | Y/— | Y/Y | Y/Y | ? | v0.8.0 (0.5× to 2×, ±6 semitones) |
| Skip silence | Y | Y | Y | — | v0.8.0 |
| Sleep timer with custom time | Y | Y | Y | Y | v0.8.0 (any minutes up to 3 h, extend, end of song; presets since v0.1.0); 1.0.0 (the last 8 s fade to silence before one pause, also through a crossfade) |
| Equaliser, Spatial Soundstage, Sing, Crossfeed & Pure Bypass | Y | Y | Y | system | v0.9.0 10-band EQ + preamp + limiter; Mid/Side **Spatial Soundstage** & **5-Node Signal Path + 1-Tap Pure Bypass** in v3.0.0; **v4.0 NOVA** adds **Sitara Sing** (`0–100%` Mid-Side vocal cut with LR4 `190 Hz` mono bass) and **Bauer Headphone Crossfeed** across Android, Desktop & Web Studio |
| A–B Practice Loop & Harmonic Camelot DJ (`1A–12B`) | — | — | — | — | **v4.0 NOVA** (`LoopRange` A–B seek bounds + 36-semitone Goertzel chromagram Camelot key & BPM ordering in `SmartQueueDj`, Desktop & Web Studio) |
| Native Rust JNI & SIMD128 WebAssembly Core | — | — | — | — | **v4.0 NOVA** (`rust/sitara-core` compiled to Android `arm64-v8a`/`armeabi-v7a`/`x86_64`, Desktop Linux `x86_64` `libsitara_core.so`, and `294 KB` SIMD128 WASM: `5,275×` fuzzy search, `3,495×` 3-gram search, `17.1×` OKLCH palette) |
| Per-song volume trim | ? | ? | ? | — | v0.9.0 (±6 dB, kept with the song) |
| Local audio files | Y | — | — | ~ | v0.10.0 (the phone's music through MediaStore and picked folders through the system folder picker; songs, albums, artists and folders; in Search with a badge; indexed on the CI emulator, not yet on a phone with a real collection) |
| Downloads exported as tagged files with lyrics | — | ? | ? | — | 1.0.0 (Opus as `.opus`, AAC as `.m4a`, tagged with title, artist, album, cover and plain lyrics, `.lrc` beside synced lyrics, to any folder you pick; not yet tried on a phone) |
| Backup and restore | Y | Y | Y | — | v0.10.0 (likes, saved albums and artists, playlists, history, per-song volume and lyric source, settings; versioned JSON, preserves ordered repeated songs, checked whole before one transaction replaces the library; no audio, no scrobbling sign-ins) |
| Several lyric sources, TTML karaoke & offline transliteration | Y | Y | ? | — | LRCLIB, YouTube Music, KuGou, **SimpMusic**, and **BetterLyrics** concurrent waterfall + **TTML syllable/word & duet parser** + **offline 6-script transliteration** (বাংলা, हिन्दी, اردو RTL, 日本語, 한국어, Cyrillic) in **v3.0.0** |
| Lyric translation | Y | Y | ~ | — | v0.9.9 (MyMemory, free daily limit; not yet checked on a phone) |
| Lyric share cards / Poster Studio | Y | — | — | — | v0.9.9 (three styles); **4-style Lyrics Poster PNG Studio** (`Artwork`/`Liquid Glass`, `Colour`, `Light`/`Editorial`, `Vinyl`) across Android, Desktop (pure-Skia 1080×1920/4:5), and Web Studio in **v3.0.0** |
| Native Desktop app (macOS, Windows, Linux) | — | — | — | — | **v3.0.0** (`:desktop` Compose Multiplatform with SkSL shaders, `mpv` JSON-IPC + fallback, `.dmg`/`.msi`/`.deb` & portable JAR) |
| Installable WebGL2 Web Studio PWA | — | — | — | — | **v3.0.0** + **v4.0 NOVA** (`site/studio/` `sitara-studio-v6` with WebGL2 `#version 300 es` + grain, live `294 KB` Rust SIMD128 WASM, Web Audio 10-band EQ, Sing, Crossfeed, A–B Loop, Camelot DJ & AutoMix, local audio + `.lrc`/`.ttml`, offline SW) |
| 10-Foot Living Cinema Mode | — | — | — | — | **v3.0.0** (Android `CinemaStage`, Desktop Cinema stage, and Web Studio isolated Cinema Mode with auto-hiding glass HUD) |
| Sitara Connect LAN Wi-Fi remote & Smart Queue DJ | — | — | — | — | **v3.0.0** (`SitaraConnectServer` 6-digit PIN zero-cloud LAN controller + `SmartQueueDj` harmonic BPM queue flow) |
| Beat-aware automix | ~ | — | — | — | 1.0.0 (tempo, beats and bar lines found on the phone and kept per song; blends start on a bar line over whole bars, tempo matched within 8 % and held on the beat, levels matched; plain crossfade without a clear beat; decoding and advancing-transport alignment checked on the CI emulator; bounded fallback when alignment cannot settle; not yet listened to on a phone) |
| Widgets | Y | Y | Y | Y | v0.9.6 (one now-playing widget, 4 × 1 resizable to 4 × 2 with the heart and progress; not yet checked on a real launcher) |
| Launcher shortcuts and themed icon | Y | Y | Y | ~ | 1.0.0 (long-press Search, Liked songs, Now Playing; a shortcut closes Now Playing or an open detail page; the adaptive icon has a monochrome layer for Android 13+ themed icons; not yet checked on a real launcher) |
| Android Auto | Y | Y | ~ | Y | v0.9.6 (library, downloads offline, search and voice, Like and Shuffle; not yet checked in a car or the Desktop Head Unit) |
| Last.fm / ListenBrainz | Y/Y | Y/— | Y/— | — | Y/Y, v0.9.8 (opt-in; now playing and scrobbles kept offline and sent once; Last.fm only in builds made with an API key; not yet tried against real accounts) |
| Playlist imports (YouTube, Spotify, M3U/CSV) | Y | ~ | Y | — | v0.9.7 for YouTube and YouTube Music links and M3U/CSV files, with a review step and resumable imports; public Spotify playlists and albums by link in 1.0.0, without a key: the first 100 songs Spotify shows publicly (longer playlists through a CSV export, with the partial-list notice kept after completion); not yet tried on a phone |
| Audio quality per network, codec readout | Y | — | — | ~ | v0.9.7 (Auto / High / Normal / Data saver for Wi-Fi and mobile data; codec and bitrate under the scrubber) |
| Palette presets, QR sharing | Y | Y | Y | — | 1.0.0 (seven palettes, each an accent with matching surfaces at AA; share sheet with a QR code drawn by Sitara's own encoder, Send link, QR card image) |
| App translations and right-to-left layout | ~ | Y | ~ | Y | 1.0.0 (Bangla, the whole app; per-app language on Android 13+; layouts mirror in right-to-left languages; no other translations yet) |
| Long-press previews of albums, playlists and artists | ? | ? | ? | ? | 1.0.0 (cover, first songs, Play, Shuffle, Save, Open, Share) |
| Predictive back on the player | ? | ? | ? | ? | 1.0.0 (Android 14+ gesture; reduced motion only dims) |
| Accessibility gate (TalkBack names, 48 dp targets, headings), 200 % text | ? | ? | ? | ? | 1.0.0 (checked on every main screen in CI; TalkBack journeys not yet walked on a phone) |
| Baseline profile and performance gates | ? | ? | ? | ? | 1.0.0 (profile recorded from startup, Home, player, Library and Search journeys and verified in the obfuscated APK; five cold starts and separate Home/Library scrolling gates on the CI emulator) |
| Dynamic, light, dark and black themes | Y | Y | Y | limited | v0.1.0; Appearance with pure black, six accents or the cover's, and a live preview in v0.9.4 |
| Google account library sync | Y | Y | Y | Y | **Not supported**: it means signing in to a Google account inside an unofficial client and replaying the session; Sitara stays signed out. Backup and restore and playlist imports cover moving a library in |
| Cast, listen together, Wear, Discord presence | Y | Y | ~ | ~ | **Not supported**: Cast needs Google's closed Cast SDK, which a GPL, store-free build does not ship; listen together needs a server Sitara does not run; Discord shows presence from phones only through a signed-in user token, against its terms. Wear: not built yet |

Not offered on purpose: nothing is labelled lossless, because YouTube audio is not.
