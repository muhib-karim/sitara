# Sitara architecture

This document describes how Sitara is put together: the module map, how data moves from a music source to the screen, how playback is wired to Media3, how stream lookups fall back, and how the code is tested and shipped.

> Status: **v7.0.0 across eight platforms**. Shared pure-Kotlin domain/source modules plus the Rust acceleration core (`rust/sitara-core`: `4,480` src LOC, `317,250 B` Binaryen v134 `-O4 --enable-simd` WASM, universal Apple `SitaraCore.xcframework` with `SitaraCoreFFI` C-ABI, and stripped 16 KB-aligned JNI `.so`/`.dll` libraries) power **Native iOS & iPadOS** (`ios/Sitara`, `5,479` Swift+Metal LOC), **Android & Tablet & Auto** (`:app`, `versionCode = 70`), **Android TV Leanback** (`SitaraTvActivity` / `SitaraTvShell`), **Desktop & Big-Picture TV** (`:desktop` for macOS/Windows/Linux with `mpv` JSON-IPC + Windows named pipe + `DesktopTvMode` + `DesktopDiscordRpc` + `DesktopSponsorBlock`), **Homepage & Web Studio PWA** (`site/studio/`, `sitara-studio-v11`), and the **Smart TV 10-Foot Web App** (`site/tv/`). Visual language: [`DESIGN.md`](../DESIGN.md) **Carbon Studio** (`#0E0F12` / `#131417` / `#181A1F`) & **Archival Gallery Paper** (`#FBF9F5` / `#F3F1EC` / `#FFFFFF`) with `10` deterministic `512x512` editorial photographs. See [PROJECT_BRAIN.md](PROJECT_BRAIN.md) and [REPORT_v700.md](reports/REPORT_v700.md).

## Goals

1. **Swap the source, keep the app.** Features talk to interfaces in `:source:api`, never to a concrete backend. A change on the streaming side is a one-module fix.
2. **Pure logic stays pure.** Queue rules, crossfade curves, loudness gain, sleep timer and the LRC parser are plain Kotlin with no Android types, so they are fast to test.
3. **One way to do each thing.** One motion object, one theme, one player controller, one settings store.
4. **Everything visible is tested.** Screens are covered by Roborazzi screenshot tests that also produce the README images.

## Module map

| Module | Kind | Responsibility |
| --- | --- | --- |
| `ios/Sitara` | Native iOS & iPadOS (`7.0.0`) | Swift 5.9 + SwiftUI + Metal `AtmosphereShader` + `AVAudioEngine` / `AVPlayer` flagship (`app.sitara.music`) consuming `SitaraCore.xcframework` (`SitaraCoreFFI`), 15 Hz zero-alloc FFT/Camelot tap, iPhone floating dock & iPad `NavigationSplitView`, 10-band EQ + AutoEQ, Bauer Crossfeed, Sitara Sing, SponsorBlock, 6-script offline lyrics, `ImageRenderer` Poster Studio, Taste DNA, Backup v2 JSON, and AltStore source (`site/altstore.json`) |
| `:app` | Android & Android TV application (`7.0.0`) | Mobile/tablet shell (`SitaraActivity`, `SitaraShell`), **Android TV Leanback** D-Pad shell (`SitaraTvActivity`, `SitaraTvShell`), adaptive tablet navigation rail & shelf clearance, dependency wiring (`LibraryContent` for Android Auto, imports, stream quality & signal path synthesis), Glance widget (`widget/`), and `10` debug photographic covers (`app/src/debug/assets/covers/`, excluded from release APKs) |
| `:desktop` | Compose Multiplatform Desktop (`7.0.0`) | Native macOS / Windows / Linux 3-pane Carbon Studio workstation (`SitaraDesktopMain`, `DesktopUi`, `DesktopStage`, `DesktopTheme`), **Big-Picture TV Mode** (`DesktopTvMode`), SkSL shader optics (`DesktopShaders`), `mpv` Unix socket + Windows named pipe audio bridge (`DesktopAudioBridge`), `AutoEqProfile`, `DesktopSponsorBlock`, `DesktopDiscordRpc`, pure-Skia Poster & Taste DNA exporter (`DesktopPosterExporter`), `Cmd/Ctrl+K` native JNI command palette, deterministic 2× Retina renderer (`DesktopScreenshotHarness` outputting `7` PNGs incl. `desktop_tv_bigpicture.png`) |
| `site/`, `site/studio/` & `site/tv/` | Static Homepage, Web Studio PWA & Smart TV Web | GitHub Pages showcase (`site/`), installable WebGL2 (`#version 300 es`, `shader.js`) + Web Audio API Studio PWA (`studio.js`, `poster.js`, `sitara-core-bridge.js`, `pkg/sitara_core_bg.wasm`, `sw.js` `sitara-studio-v11`), AltStore feed (`site/altstore.json`), and dedicated `site/tv/` (`index.html`, `tv.css`, `tv.js`) 10-foot D-Pad & Gamepad Smart TV web interface sharing `site/glass.css`, `site/shared.js`, visibility/reduced-motion loop pausing, DOM-aligned EQ curve centers, self-hosted `Inter` webfonts (`site/assets/fonts/`), and `10` `512x512` editorial photographs (`site/assets/covers/`) |
| `rust/sitara-core` | Rust Core (`7.0.0`: C-ABI + JNI + SIMD128 WASM) | Native & Binaryen v134 `-O4` WASM acceleration core (`317,250 B` `sitara_core_bg.wasm`, `SitaraCore.xcframework`, stripped 16 KB-aligned `libsitara_core.so` for Android ABIs & Linux x64, Windows `sitara_core.dll`, C header `include/sitara_core.h`) for flat CSR 3-gram search (`5.89 µs` 10k / `7,203.55×`, `6.44 µs` 100k), `StudioDspChain`, `const` LUT OKLCH palette extraction (`36.81 µs`), 6-script zero-alloc transliteration, Goertzel Camelot key + BPM, 4× True Peak + LR4 `190 Hz` Sitara Sing & Bauer Crossfeed, Radix-2 FFT + LUFS, and zero-copy LRC/TTML parsing |
| `:core:model` | Pure Kotlin | Domain types: `Track`, `Album`, `Artist`, `Playlist`, `Queue`, `LyricsLine`, `LyricsWord`, duet alignment; `AutoEqProfile`, `AudioOutputRoute`, `PlayerArtStyle`, `SponsorCategory`, `SponsorSegment`; `SurfaceMaterial`, `CrossfeedMode`, `LoopRange`, `HarmonicKey` + `harmonicCompatibility`; `AudioSignalPath`, `SignalNode`, `BitExactVerdict`; `SonicDna`; `Listen`, `StatsRange`, `ListeningStats` |
| `:core:common` | Pure Kotlin | `SitaraNativeCore` JNI loader + pure-Kotlin fallback, `OklchPalette`, result types, coroutine dispatchers, time/formatting helpers, `FuzzySearch`, `InstantCatalogueCache` (single-flight LRU + SWR) |
| `:core:data` | Android library | DataStore-backed settings (theme, motion, sound, `pureBypass`, Wi-Fi-only downloads, search/library prefs); `LibraryStore` (Room, schema exported to `core/data/schemas`) for likes, history, stats, saved albums/artists, playlists, queue, lyrics cache, volume trims, scrobble outbox with Keystore-sealed tokens (`scrobble/`), resumable playlist imports (`imports/`), local audio index (`local/`), versioned JSON backups (`backup/`), tagged Opus/MP4 + `.lrc` export (`export/`), and automix beats (`beats/`) |
| `:core:player` | Android library | `PlaybackService` (Media3 media library session + ExoPlayer), `PlaybackEngine`, `PlayerController`, `SoundAudioProcessor` (chaining `LoudnessLeveller`, 10-band `Equaliser`, `SpatialSoundstage` with 120 Hz bass mono-lock, and 1-tap Pure Bypass), `AudioSpectrumTap` (zero-permission 24-band PCM FFT), `AudioSignalPathBuilder`, `SmartQueueDj` (harmonic BPM ordering), `SitaraConnectServer` (LAN Wi-Fi remote with 6-digit PIN), `PrefetchingStreamResolver`, `SongDownloads`, `Crossfader` + `automix/` beat-matched blending, `SleepTimer` |
| `:core:designsystem` | Android library | Contrast-checked theme tokens (`>= 4.5:1`), 7 palettes + Material You + From Artwork + Pure black, `SitaraMotion`, Haze glass + API 33+ AGSL `LiquidGlassShader` (refraction/dispersion/Fresnel), smoothstep `ArtworkMesh`, `AmbientOrbitalCanvas`, Coil cover analysis & themes, icons and shared components |
| `:source:api` | Pure Kotlin | Contracts: `SearchSource`, `SearchSuggestionSource`, `ChartsSource`, `HomeFeedSource`, `ScrobbleClient`, `MoodsSource`, `MusicSource`, `BrowseSource`, `RadioSource`, `StreamResolver`, `LyricsProvider`, `HealthCheck` |
| `:source:fake` | Pure Kotlin | Deterministic sample catalogue whose `sample:cover/` images the debug image loader draws from their colours: fixture for tests, Roborazzi baselines, and Desktop showcase renders (`debugImplementation` on Android) |
| `:source:scrobble` | Pure Kotlin (JVM) | `ListenBrainzClient` and Last.fm (`LastFmAuth`, `LastFmClient`) over OkHttp mapped to `SendOutcome` |
| `:source:spotify` | Pure Kotlin (JVM) | `spotifyLinkFrom` and `SpotifyEmbedReader` reading public playlists/albums via `__NEXT_DATA__` |
| `:source:lyrics` | Pure Kotlin (JVM) | LRC, enhanced word-timed LRC, and syllable/duet `TtmlParser`; `LrclibLyricsProvider`, `SimpMusicLyricsProvider`, `BetterLyricsProvider`, `KugouLyricsProvider`, `LyricsSources` concurrent ranked waterfall + `LyricsChoices`; offline 6-script `LyricsTransliterator` (Bangla, Hindi, Urdu, Japanese, Korean, Cyrillic); `MyMemoryTranslator` |
| `:feature:home` | Android library | `OnlineHomeLoader` and Home/Mood screens with mood chips, Quick picks, Listen again, Your likes, carousels, placeholders, and offline fallback |
| `:feature:search` | Android library | Search field with debounced states, recent searches, Moods & genres tiles, and live suggestions |
| `:feature:library` | Android library | Library (Liked songs, Downloads, Recently played, playlists/songs/albums/artists grid & list), On this phone (`LocalScreen`), Import playlist, Your stats + Zero-Cloud `SonicDna` card (`StatsScreen`), and artist/album/playlist detail screens |
| `:feature:player` | Android library | Floating Mini-Player & full Liquid Glass player sheet, harmonic `WaveformScrubber`, `AudioPipelineSheet` (5-node Signal Path + 1-tap Pure Bypass), 10-foot `CinemaStage`, Up next / Lyrics pager, karaoke word sweep + source picker + Translate, 4-style `LyricShare` poster studio (`Artwork`/`Colour`/`Light`/`Vinyl`), 10-band EQ + Spatial panel, speed/pitch and sleep timer sheets |
| `:feature:settings` | Android library | Appearance (theme, pure black, Material You, accents, artwork colours, live preview), reduced motion, Playback quality, Library (Import, Backup/restore), Sound (EQ, Pure Bypass, loudness, skip silence, crossfade/Automix), Listening history & Scrobbling, Downloads |
| `:source:youtube` | Pure Kotlin (JVM) | YouTube Music search, browse, Home (`FEmusic_home`), moods/suggestions, radio, charts, `InstantCatalogueCache` integration, stream resolution via NewPipeExtractor (`FallbackStreamResolver` with visionOS/iOS routes), and `YouTubeMusicLyricsProvider` |

## Dependency graph

Arrows point from a module to the modules it depends on (direct project dependencies only). Feature modules never depend on each other; anything shared moves down into a core module. `:core:common` is a leaf module with no project dependencies.

```mermaid
graph TD
    ios["ios/Sitara (SwiftUI + Metal)"]
    app[":app (Android & TV)"]
    desktop[":desktop (macOS / Windows / Linux)"]
    web["site/studio & site/tv (WebGL2 PWA)"]
    rust["rust/sitara-core (C-ABI + JNI + SIMD128 WASM)"]

    subgraph feature
        home[":feature:home"]
        search[":feature:search"]
        library[":feature:library"]
        fplayer[":feature:player"]
        settings[":feature:settings"]
    end

    subgraph core
        designsystem[":core:designsystem"]
        cplayer[":core:player"]
        data[":core:data"]
        common[":core:common"]
        model[":core:model"]
    end

    subgraph source
        api[":source:api"]
        fake[":source:fake"]
        lyrics[":source:lyrics"]
        youtube[":source:youtube"]
        scrobble[":source:scrobble"]
        spotify[":source:spotify"]
    end

    ios -.->|C-ABI SitaraCoreFFI| rust
    app --> home & search & library & fplayer & settings
    app --> cplayer & data & youtube & lyrics & scrobble & spotify & common
    app -. debug and tests .-> fake
    desktop --> model & common & api & youtube & lyrics & scrobble & spotify & fake & rust
    cplayer -.->|JNI| rust
    web --> rust
    home & search & library & fplayer & settings --> designsystem
    home & search & library & fplayer & settings --> model
    fplayer --> lyrics
    settings --> data
    cplayer --> api & model
    data --> model
    designsystem --> model
    fake --> api & lyrics
    youtube --> api & lyrics & common
    lyrics --> api
    scrobble --> api
    spotify --> api
    data --> api
    api --> model
```

Rules enforced in review:

- `:core:model`, `:core:common`, `:source:api`, `:source:fake`, `:source:lyrics`, `:source:spotify` and `:source:youtube` stay free of Android dependencies.
- User-visible text lives in each module's `res/values/strings.xml` (prefixed per module: `app_`, `ds_`, `player_service_`, `home_`, `library_`, `player_`, `search_`, `settings_`) with a `values-bn` translation; model enums are named through `:core:designsystem`'s `displayName()`. `TranslationsTest` checks both.
- Only `:app` chooses concrete sources. Home's chart, search, detail pages, radio and streams use YouTube (`YouTubeMusicSource`, `youTubeStreamResolver()`); lyrics use `LrclibLyricsProvider` and `YouTubeMusicLyricsProvider` through `LyricsSources`, translations `MyMemoryTranslator`; the Library tab and Home's shelves read only `LibraryStore`. The sample source is a fixture: it reaches only debug builds and tests.
- UI modules depend on `:core:designsystem` for every colour, shape, spring and duration. Hard-coded values in feature code are a review comment.

## Data flow

Sitara follows unidirectional data flow. State flows down as immutable objects; user intent flows up as events.

```mermaid
flowchart LR
    src["MusicSource<br/>(:source:api)"] -->|suspend calls| vm["AppViewModel"]
    vm -->|StateFlow&lt;UiState&gt;| ui["Compose screens"]
    ui -->|events| vm
    vm -->|commands| pc["PlayerController facade<br/>(:core:player)"]
    pc -->|buffered until ready| eng["PlaybackEngine<br/>(in PlaybackService)"]
    eng -->|StateFlow&lt;PlaybackSnapshot&gt;| vm
    ds["DataStore settings<br/>(:core:data)"] -->|Flow| vm
    lib["LibraryStore (Room)<br/>(:core:data)"] -->|Flow| vm
    eng -->|play counted| lib
```

1. **Source.** A `MusicSource` exposes suspending calls and flows for home shelves, search, albums, playlists and track metadata, returning `:core:model` types.
2. **ViewModel.** In Phase A one `AppViewModel` combines the fake source, settings and playback state into immutable UI state exposed as `StateFlow`. Repositories with caching arrive with the real source in Phase B.
3. **Errors.** `:core:common` provides an `Outcome` type for results that can fail.
4. **Compose.** Screens are stateless functions of `UiState` plus an event callback. This is what makes them easy to preview and screenshot-test with fake state.
5. **Settings.** Theme mode, reduced motion and playback preferences live in DataStore and are observed as flows, so changes apply instantly without restarts.

### Playback

```mermaid
sequenceDiagram
    participant UI as Player UI
    participant PC as PlayerController (facade)
    participant E as PlaybackEngine
    participant X as ExoPlayer
    participant R as StreamUriResolver
    UI->>PC: play(tracks, index)
    PC->>E: play (buffered by EngineGate until the service is up)
    E->>E: QueueState.setQueue (entries with unique ids)
    E->>X: setMediaItems(sitara://track/<id> for every entry)
    X->>R: open item (loader thread)
    R-->>X: https stream URL from the StreamResolver
    X-->>E: onMediaItemTransition / ENDED / pause at item end
    E-->>UI: PlaybackSnapshot flow (queue, position, playing)
```

- **The service owns playback.** `PlaybackService` creates ExoPlayer and a `PlaybackEngine` and keeps them for as
  long as the service lives. Screens only attach and detach, so auto-advance, system Next/Previous (notification,
  Bluetooth, Android Auto) and the sleep timer keep working with no UI.
- **`PlayerController` is a facade.** Connecting a `MediaController` binds the service. Commands go to the engine
  through `EngineGate`, which buffers anything sent before the engine exists and replays it once. Reconnecting never
  reloads the player.
- **The queue engine is pure Kotlin** (`QueueState`). Entries carry unique ids, so a track queued twice is
  unambiguous. Shuffle keeps the original order, so turning shuffle off restores it with the same entry selected.
  The engine mirrors the queue into ExoPlayer as a playlist: shuffling reorders around the playing item without
  reloading it, and repeat modes map onto the player's.
- **Streams are resolved lazily.** Items use `sitara://track/<id>` URIs; a `ResolvingDataSource` asks the
  `StreamResolver` for a URL when ExoPlayer opens the item. Only `sitara://` and https may be loaded (`StreamPolicy`).
- **The session is filtered.** `ControllerPolicy` gives the app (identified by binder uid) full access, gives system
  surfaces transport controls only, and rejects other apps. External media items are refused.
- **The queue survives the process.** `PlaybackService` asks the app for the saved queue when it starts and
  `PlaybackEngine.restore`s it paused at the same song and position, unless the listener already queued something.
  `keepSaving` hands the app the queue once a change settles (1 s), whenever playback pauses, every 15 s while
  playing and when the service is destroyed; an empty queue never overwrites the saved one. The conversion
  (`QueueState.toSaved` / `SavedQueue.toQueueState`) is pure: play order, the unshuffled order as indices, the
  current index, position and repeat mode, with fresh entry ids on the way back. Room keeps it in `queue_entries`
  and a one-row `queue_state`; a save that only moves the position rewrites that one row.
- **Resuming without the app.** `MediaButtonReceiver` starts the service for a headset or Bluetooth play button,
  and `onPlaybackResumption` restores the saved queue and hands its items to Media3 (also for Android's resume card).
- **System controls.** Media items carry title, artist, album and the cover URL; the session's bitmap loader fetches
  the cover for the notification, lock screen and Bluetooth displays. ExoPlayer handles audio focus (ducks, pauses
  for a call and resumes after it) and pauses when the output becomes noisy (headphones unplugged, Bluetooth gone).
  The service keeps running when the app is swiped away while music plays, and stops if it is paused or empty.
- **The sleep timer** counts minutes on `elapsedRealtime` (monotonic) toward a deadline it re-reads every second, so
  extending a running timer moves the deadline without a restart; or it pauses at the end of the current item using
  ExoPlayer's pause-at-end.
- **Gapless joins.** The engine works out the entry the player moves to by itself (`QueueState.followingEntry`: the
  next one, the first one under repeat all, none under repeat one, at the end of the queue or when the sleep timer
  stops after this song). Once playback runs, each new following entry is handed to `PrefetchingStreamResolver`, which
  resolves its stream in the background and holds it (one song; a newer one cancels the lookup; a failed or
  30-minute-old one is looked up again). When ExoPlayer's loader reaches that item, the stream is ready, so the
  playlist joins without inserted silence. Downloaded songs are skipped; they play from the cache.
- **Speed and pitch** (`PlaybackTuning` in `:core:model`) are ExoPlayer playback parameters: speed 0.5 to 2 in steps of
  0.05, pitch as a ratio of 2^(semitones/12) for ±6 semitones. The engine holds them for the service's life (not
  saved), applies them through `PlayerPort.setTuning`, and the crossfade tail copies them. Positions stay in media
  time, so lyrics follow the song at any speed.
- **Skip silence** sets `skipSilenceEnabled` on both players, which switches Media3's silence-skipping processor in the
  audio chain after the leveller.
- **Downloaded songs play from the download cache.** The player's data source is a read-only `CacheDataSource` over
  the download cache, keyed by the `sitara://track/<id>` URI, with the resolving data source as its upstream. A
  downloaded song is read from the device and never resolved; any other song streams and is not written to the
  cache. See [Downloads](#downloads).
- **Normalisation** (`LoudnessLeveller`, run by `SoundAudioProcessor` in ExoPlayer's audio sink). NewPipeExtractor
  does not pass on YouTube's loudness values (`ResolvedStream.loudnessLufs` stays empty), so the level is measured as
  it plays: the gated (above −50 dBFS) RMS level over about 3 s, unweighted, as an approximation of LUFS; gain toward
  the target (−14 LUFS by default), at most +6 dB and at most −15 dB, moving no faster than 3 dB/s down and 1 dB/s up,
  ramped across each buffer, and a boost never lifts a peak past −1 dBFS. Off, audio passes through bit-exact.
  16-bit and float PCM are levelled; other encodings pass by.
- **Equaliser** (`Equaliser`, after the leveller in `SoundAudioProcessor`). Ten peaking biquads (RBJ cookbook, Q for
  one octave) at 31.25 Hz to 16 kHz, ±12 dB, in direct form I with double-precision state, after a preamp that also
  carries the current song's volume trim (`song_gain`, Room schema 3). Gains glide at 240 dB/s: the filters are
  re-designed every 32 frames and the preamp is ramped per sample, so moving a slider never clicks. A band at 0 dB keeps
  running until its memory has caught up with its input, then drops out; flat settings with no trim pass audio through
  bit for bit. Bands at or above 0.45 × the sample rate stay flat. Headroom is the listener's (each preset's preamp
  cancels its largest boost); a peak limiter with instant attack and a 40 dB/s release holds every sample under 0.99,
  so boosts squash rather than clip. A seek or a new stream (the processor's flush) clears the filter memory.
- **Phone equaliser** (`SystemEqualiserSession`). With "Use phone equaliser" on and an app answering
  `ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL` (queried in the manifest), the built-in equaliser is set flat and the
  player's audio session is announced with `ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION` while the player is buffering or
  ready; it is closed on idle or ended, when the listener switches back, when the session changes and when the service
  ends. The crossfade tail adopts the main player's audio session (reported asynchronously by ExoPlayer), so the
  phone's equaliser shapes it too. Settings → Sound → Equaliser opens the phone's panel for that session.
- **Crossfade** (`Crossfader`, timing rules in `Crossfade`). Ten seconds before the last N seconds of a song, a second
  ExoPlayer (the tail, without audio focus) loads that song at the fade point, and a `PlayerMessage` fires when the
  main player reaches it. The tail starts; once its output runs, both play the same audio for 80 ms while the main
  player's volume goes to zero; then the main player seeks to the next item and the two fade with equal-power curves,
  timed by the tail's own position. The main player keeps the session, the queue, the engine's state and the saved
  position, so system controls, Up next edits, persistence and restore work exactly as without crossfade. Songs from
  the same album (gapless), repeat one, an end-of-song sleep stop, the end of the queue and songs shorter than two
  fades do not fade. Pausing, seeking, skipping, any other item change, an interruption (a call) or a settings change
  stops the tail and restores full volume; a tail that is not ready in time, stalls or fails falls back to the normal
  gapless change or ends the fade on time. The tail's leveller starts from the main player's level.
- **Lyrics** are parsed into timed lines and words, keeping the original text and syllables. The UI derives the active
  line and the karaoke character sweep from the position; unsynced lyrics are shown as static text.
- **Android Auto** connects to `PlaybackService`, a `MediaLibraryService` (the manifest also lists the platform's
  `MediaBrowserService` action, and the app declares itself a car media app). `ControllerPolicy` gives the car `BROWSE`
  access: transport, the library commands and setting one media item; the notification keeps `PLAYBACK_ONLY`.
  `LibraryBrowser` (pure Kotlin) maps media ids such as `liked`, `album/<id>` and `song/<parent>/<track>` (segments
  URL-encoded) to `LibraryContent`, pages lists, reuses a catalogue answer for the song picked from it, and answers an
  empty search when YouTube Music cannot be reached. A picked song goes to the engine (`play(list, index)`), and the
  session is handed the engine's own playlist back, as for playback resumption. Like and Shuffle reach the car as the
  session's media button preferences, the same buttons as the notification.
- **The home-screen widget** (`:app`, Glance) reads `SitaraApplication.widgetStates`: the engine's state with the
  heart and whether a saved queue exists, passed through `shownWidgetStates`, which lets a change of song, play state,
  heart or failure through at once and position only in 15 s steps, and has the engine report its position every 15 s
  while playing. `updateAll` runs only with a widget placed. Buttons are Glance action callbacks that drive the engine
  on the main thread; with no player running, play goes to Media3's `MediaButtonReceiver`, which starts the service in
  the foreground and resumes the saved queue through `onPlaybackResumption`.

### Downloads

```mermaid
flowchart LR
    ui["Song menu / Download all"] --> vm["AppViewModel<br/>(skips done or running)"]
    vm --> sd["SongDownloads"]
    sd -->|"DownloadRequest(id, sitara://track/id,<br/>song details as data)"| svc["SitaraDownloadService<br/>(foreground, dataSync)"]
    svc --> dm["Media3 DownloadManager<br/>(Wi-Fi only = unmetered requirement)"]
    dm --> rs["StreamUriResolver<br/>(fresh URL per start or resume)"] --> net["YouTube stream"]
    dm --> cache[("SimpleCache<br/>files/downloads")]
    player["PlaybackService player<br/>(read-only CacheDataSource)"] --> cache
    sd -->|"StateFlow&lt;List&lt;SongDownload&gt;&gt;"| vm
```

- A download is Media3's `DownloadRequest` with the song id as its id and `sitara://track/<id>` as its URI, the same
  URI the player loads, so both use the same cache key. The download's data source resolves the stream with the same
  `StreamUriResolver` (it reads the song from the request's data), so a resumed download gets a fresh signed URL.
- The song's details (title, artist, album, length, cover colours and URL, artist id) are encoded into the request's
  data (`DownloadedTrack`, a versioned binary format; unreadable entries are skipped), so the Downloads list needs
  neither the network nor a Room migration.
- `SongDownloads` mirrors Media3's download index into a `StateFlow` of `SongDownload`s (newest first), polling
  progress once a second only while something downloads, and maps Media3 states to `DownloadState`: waiting, waiting
  for Wi-Fi, waiting for a connection, downloading (percent), downloaded, failed.
- `SitaraDownloadService` is a Media3 `DownloadService` in the foreground with a progress notification, so downloads
  finish after the app closes. It has no scheduler: while a download waits for Wi-Fi the service stays in the
  foreground (Android 12 and later allow nothing else). Opening the app resumes downloads left over from a killed
  process.
- "Wi-Fi only" (on by default) sets the manager's requirement to an unmetered network; off, any network.
  "Remove all downloads" removes every download and its cached data. Storage used is the sum of downloaded bytes.

### Lyrics

```mermaid
flowchart LR
    vm["AppViewModel<br/>(current song changes)"] --> ls["LyricsSources<br/>(all at once, 10 s each)"]
    ls --> lr["LrclibLyricsProvider"] & yt["YouTubeMusicLyricsProvider"]
    lr & yt -->|"by song id and source"| c["Room lyrics_cache"]
    lr -->|"miss"| g["LRCLIB /api/get, then /api/search"]
    yt -->|"miss"| n["youtubei/v1/next: Lyrics tab"] --> b["youtubei/v1/browse: the tab's page"]
    ls -->|"rank, then the pick<br/>(Room lyrics_choice)"| ui["LyricsState: Loading / Found(lyrics, matches) / NotFound / Failed"]
    ui -->|"Translate on"| t["MyMemoryTranslator"] -->|"by song, source, language"| tc["Room lyrics_translation"]
```

- `LyricsProvider` (`:source:api`) returns parsed `Lyrics` (with the source's name, the text's licensor and the song the
  source matched: title, artist, length), null for "none", and throws when the service fails. Each provider caches its own
  raw answers by song id: found lyrics for good, "none found" for a week, errors never.
- **LRCLIB** (`LrclibLyricsProvider`) cleans the video title first (`lyricsQuery`: drops "(Official Video)"-style labels
  and a " | …" tail, reads "Artist - Song" titles), asks `/api/get` and falls back to `/api/search`. LRCLIB is a free,
  open lyrics database whose API needs no key or account and asks clients to identify themselves
  ([lrclib.net/docs](https://lrclib.net/docs)); requests carry `User-Agent: Sitara (<repository URL>)` and nothing about
  the device or listener.
- **YouTube Music** (`YouTubeMusicLyricsProvider`, `:source:youtube`) reads the Lyrics tab of a song's watch page with
  the same WEB_REMIX InnerTube requests the app already makes for Home and suggestions: `next` names the tab's browse id
  (by its `MUSIC_PAGE_TYPE_TRACK_LYRICS` page type), `browse` returns the plain text and its licensor ("Source:
  Musixmatch"). This is YouTube Music's own client interface, not a documented public API, like the rest of the app's
  YouTube access; it gives plain lyrics only. Tests use responses recorded from music.youtube.com, trimmed and with the
  lyric text replaced.
- No other source was added. The services checked either need a key or an account (Musixmatch, Genius, whose API does
  not return lyric text anyway) or are scrapers of other sites or unofficial endpoints (lyrics.ovh, NetEase, KuGou, QQ
  Music), which this project does not use.
- **Ranking** (`LyricsSources`): synced before plain, then lyrics whose matched song is as long as this one within 2 s
  (LRCLIB's own tolerance), then an exact title and artist (case-insensitive, against the title as uploaded or cleaned);
  ties keep the providers' order (LRCLIB, then YouTube Music). A source that throws or says nothing within 10 s is left
  out; with nothing found and a source failed, the lookup fails so it can be tried again. The source the listener picks
  in the sheet is kept per song (`lyrics_choice`) and comes first while it still has lyrics for the song.
- Room 7 keyed `lyrics_cache` by song and source (rows from version 6 became LRCLIB's) and added the matched song and the
  licensor; Try again on "No lyrics found" deletes the song's "none found" rows before asking again.
- **Translation** (`MyMemoryTranslator`): only while Translate is on, the shown lyrics' distinct non-blank lines go to
  MyMemory's public `GET /get` endpoint, joined with newlines in requests of at most 500 bytes, with
  `langpair=autodetect|<target>`; MyMemory needs no key, allows 5,000 characters a day per address for anonymous use
  ([usage limits](https://mymemory.translated.net/doc/usagelimits.php)), and is credited next to every translation.
  Lines MyMemory merges are asked one by one; a request answered "two distinct languages" leaves its lines as they were
  (all of them: "already in that language"). Failures are typed (`TranslationProblem`: offline, daily limit, same
  language, service) so the page words each one. Room 8 keeps translations per song, source and language
  (`lyrics_translation`). The target is the app's language until the listener picks another, which the settings keep.
- **Cards** (`LyricShareCard`, `LyricShareSheet`): the card is laid out at 360 × 450 dp at a fixed three pixels to the
  dp, so it is 1080 × 1350 px on any phone, and shown scaled to the sheet's width; Share image records the card into a
  `GraphicsLayer`, writes it as a PNG under the app's cache (`shared/`) and offers it through the FileProvider with read
  access for the chosen app only (`shareImage`, also used by the stats card).
- Lines take the full width so a right-to-left line (Urdu, Arabic) starts at the right edge; Bangla, Devanagari and
  Arabic-script text falls back from Inter to the system's fonts, checked in screenshot fixtures.

### Scrobbling

```mermaid
flowchart LR
    t["ListeningTracker<br/>(time heard, pauses left out)"] -->|"new play"| np["Scrobbling.onPlayStarted<br/>now playing, not retried"]
    t -->|"Listen at each checkpoint"| r["scrobbleTargets<br/>&gt;30 s, half or 4 min heard;<br/>paused; library only"]
    r -->|"insert, ignore if kept"| o["ScrobbleOutbox<br/>(Room scrobble_outbox)"]
    o -->|"something new"| w["ScrobbleWorker<br/>WorkManager: connected,<br/>exponential back-off"]
    w -->|"oldest 50 at a time"| c["ListenBrainzClient /<br/>LastFmClient"]
    c -->|"SENT: mark sent_at"| o
```

- The rule is the one Last.fm and ListenBrainz share (`scrobbleCounts` in `:core:model`): a song longer than 30 s
  counts once half of it, or 4 minutes, is heard. The time heard comes from `ListeningTracker`, so pauses and
  buffering add nothing, a seek adds only what is then played, and repeat-one starts a new play.
- `scrobble_outbox` (Room 6) keys each row by service, song and start, so the same play reported again at a
  later checkpoint is ignored, and each service has its own row. A row is marked `sent_at` once its service took it
  and kept for 30 days, so a play still being reported is never sent twice. A send cut off between the service's
  answer and the mark resends the same listen with the same start time, which the services are expected to keep as
  one listen (not checked against a real account).
- `ScrobbleOutbox.send` drains a service oldest first, 50 at a time (Last.fm's limit). A refused batch is sent again
  play by play and only a play refused on its own is dropped; "try later" (no connection, HTTP 429/5xx, Last.fm 11,
  16, 29) keeps every row and the worker returns `retry`; "sign in again" (HTTP 401, Last.fm 9) marks the account
  and plays keep waiting.
- `ScrobbleAccounts` keeps user names, Pause and "only songs in your library" in a DataStore of its own; tokens and
  session keys are sealed with AES-GCM under a key in the Android Keystore before they are written.
- Last.fm's API key and shared secret are build config fed by the `LASTFM_API_KEY` and `LASTFM_SHARED_SECRET` Gradle
  properties or environment variables (the release workflow's secrets); without them the Last.fm row says the
  build has no key.

### Songs on the phone

```mermaid
flowchart LR
    ms["MediaStore<br/>(music permission)"] -->|"files with tags"| idx["LocalIndex"]
    saf["Picked folders<br/>(Storage Access Framework,<br/>kept read grant)"] -->|"files; tags from<br/>MediaMetadataRetriever"| idx
    idx -->|"new and changed files only;<br/>gone files dropped"| room["Room 9<br/>local_songs, local_folders"]
    room -->|"duplicates folded"| vm["AppViewModel.local"]
    vm --> lib["On this phone, Search"]
    vm -->|"local:content://… ids"| q["Queue"]
    q -->|"StreamUriResolver hands<br/>over the content URI"| exo["ExoPlayer"]
```

- **Ids.** A song on the phone has the id `local:` followed by its content URI (`localTrackId`, `Track.localUri` in
  `:core:model`). Likes, playlists, history, the saved queue, scrobbles and backups store it like any id and play the
  file without asking the index. `StreamUriResolver` returns that URI for a queued song instead of resolving a stream;
  only songs in the queue get that far, so the exported session cannot be used to open other content. The prefetcher,
  downloads (`toDownload`), radio and ListenBrainz's `origin_url` skip these ids, and YouTube Music's lyrics source
  ignores them (it reads video ids only); LRCLIB looks them up by their tags.
- **Readers** (`AndroidAudioReaders.kt`). `MediaStoreAudio` lists `IS_MUSIC` audio with its tags (title, artist, album,
  duration, track number; MediaStore's `TRACK` keeps the disc in the thousands). It runs only with `READ_MEDIA_AUDIO`
  (Android 13+) or `READ_EXTERNAL_STORAGE` (up to 12, `maxSdkVersion` 32), asked for from On this phone. `FolderAudio`
  walks a picked tree with `DocumentsContract` (audio MIME types) and reads tags with `MediaMetadataRetriever`; it runs
  only while `ContentResolver.persistedUriPermissions` holds the tree's read grant, taken with
  `takePersistableUriPermission` when the folder is picked.
- **Index** (`LocalIndex`). Each place (the phone's music, each folder) is scanned on its own: files whose size and
  modified time match the stored row keep it and their date added; new and changed files are read; rows for files that
  are gone are deleted, all in one transaction per place. A place that cannot be read (no permission, a revoked grant,
  a `SecurityException` mid-scan) keeps its rows, and a folder is marked `linked = false` until Relink folder picks it
  again. Missing or blank tags (and MediaStore's `<unknown>`) become the file name, "Unknown artist" and "Unknown
  album". A cover is the first embedded picture found for an album and artist, copied once into the app's files.
  Duplicates (same title, artist and album, lengths within 2 s) are folded when listed, the phone's copy first, so
  removing one copy brings the other back on the next scan.
- **When.** The app rescans when it starts, when On this phone opens or the app returns to it, after the permission
  answer, and after a folder is picked or relinked.

### Backup and restore

- `LibraryBackups.export` reads everything in one transaction (`BackupDao.snapshot`) and writes one JSON document with
  `org.json` (the platform's, no new dependency). The app writes it through `CreateDocument` with mode `"wt"`.
- `LibraryBackups.restore` parses the whole text and checks every value's type before anything is written: a cut-off
  file (it still names the format) is `DAMAGED`, other text is `NOT_A_BACKUP`, a higher `schemaVersion` is
  `NEWER_VERSION`. A good file replaces liked songs, saved albums and artists, playlists (new ids, same order), history,
  volume trims and lyric choices in one Room transaction (`BackupDao.replaceAll`); the settings map is then applied
  through `SettingsCodec`, so old keys carry over the way they do for an old install. The settings store is not part of
  the Room transaction. Repeats that the library cannot hold (a song twice in one playlist) are kept once.
- Out of a backup: the audio (downloads, files on the phone), picked folders and their grants, scrobbling accounts and
  their tokens, the saved queue and the caches (lyrics, translations, covers). Songs on the phone are kept by their
  content URI.
- `schemaVersion` 1 is the first; a change of shape bumps it and teaches `restore` to read the older one.

```json
{
  "format": "sitara-backup",
  "schemaVersion": 1,
  "appVersion": "0.10.0",
  "createdAt": 1792540800000,
  "liked": [{"track": {"id": "x7kGuhlXmFI", "title": "Paper Lanterns", "artist": "Orchid Lane", "album": "Harbour Lights",
             "durationMs": 214000, "artworkColors": [-6587393, 42], "artworkUrl": "https://…", "explicit": false,
             "artistId": "UC…"}, "likedAt": 1792500000000}],
  "savedAlbums": [{"id": "OLAK5uy_…", "title": "Harbour Lights", "artist": "Orchid Lane", "year": 2024,
                   "artworkColors": [-6587393], "savedAt": 1792500000000}],
  "savedArtists": [{"id": "UC…", "name": "Orchid Lane", "artworkColors": [-6587393], "savedAt": 1792500000000}],
  "playlists": [{"name": "Road trip", "createdAt": 1792400000000, "updatedAt": 1792450000000,
                 "songs": [{"track": {"id": "local:content://media/external/audio/media/42", "…": "…"}, "addedAt": 1792400000000}]}],
  "history": [{"track": {"…": "…"}, "playedAt": 1792300000000, "listenedMs": 182000},
              {"track": {"…": "…"}, "playedAt": 1700000000000, "listenedMs": null}],
  "songVolume": [{"trackId": "x7kGuhlXmFI", "trimDb": -3}],
  "lyricsSource": [{"trackId": "x7kGuhlXmFI", "provider": "youtube-music"}],
  "settings": {"dark_mode": "DARK", "translation_language": "bn", "…": "…"}
}
```

## Stream source fallback

The most common failure in streaming clients is the upstream service changing or refusing one client. Sitara treats that as a normal operating condition rather than an emergency.

```mermaid
flowchart TD
    req["resolve(track)"] --> chain["FallbackStreamResolver<br/>(:source:api)"]
    chain -->|1| np["NewPipe extraction<br/>(Android client + visionOS streams)"]
    chain -->|2| vos["visionOS player response"]
    chain -->|3| ios["iOS player response"]
    chain --> out["ResolvedStream, or StreamUnavailableException with every cause"]
```

- `StreamResolver` turns a track into a playable stream. `youTubeStreamResolver()` registers three routes in a fixed order: NewPipe's full extraction (`YouTubeStreamResolver`), then the visionOS and iOS clients asked directly through NewPipe's `YoutubeStreamHelper` (`ClientStreamResolver`). NewPipe's extraction fails as a whole when YouTube refuses its Android request (UNPLAYABLE, LOGIN_REQUIRED), which is why the other clients are asked on their own.
- `FallbackStreamResolver` tries the routes in order and stops at the first stream. The route that served a song is asked first for that song for the rest of the process. When every route fails, the exception carries each cause (also as suppressed exceptions, so logcat shows them).
- None of the routes passes a bot check aimed at the device's network, and YouTube can close any of them. A proof-of-origin token provider is still open.
- When every route fails, the player stops with an error. `PlaybackEngine.onPlayerError` marks that queue entry as failed; Now Playing swaps the scrubber for "Couldn't play this song" with Try again and Skip, and the mini player swaps Play for the same two actions. Try again reloads the song from where it stopped, which looks the stream up afresh. A failure never skips on its own: a refusal usually hits the next song too, and auto-skipping would run through the whole queue in seconds.

## Testing strategy

| Layer | Tools | What is covered |
| --- | --- | --- |
| Pure logic | JUnit 4/5, Turbine, coroutine test time | Queue engine (unique entries, shuffle restore, repeat), playback engine against a fake player (queue hand-off, transitions, end-of-queue restart, sleep timer and its extension, restore, save triggers, a failed song (marked, retried, skipped, never skipped on its own), which song is prepared ahead after a skip, shuffle, queue edit and repeat change, speed and pitch), the one-slot stream prefetch (hand-over, wait, replace, failure, expiry), speed and pitch limits, lyric timing at 1.5x, saved queue round trip (shuffle order, broken data), Home feed shelves, download state mapping and the downloaded-song codec, Download all selection, byte formatting, loudness levelling (target, boost cap, gate, slew, peak ceiling, bit-exact when off), crossfade rules and curve, LRCLIB lookups against an interceptor (exact, search fallback, best match, cache freshness, errors, User-Agent), lyric title clean-up, an LRCLIB-shaped LRC fixture (offset, repeated timestamps, blank break), command gate, controller and stream policies, crossfade and LUFS maths, LRC and enhanced LRC parsing, karaoke sweep, sheet geometry, palette to theme mapping, settings codec, fake source, YouTube song mapping, audio stream selection, OkHttp downloader request/response mapping (interceptor, no network), stream fallback order and per-song memory, player-response audio selection and refusals, search states |
| Library store | Robolectric, in-memory Room | Liked songs, capped history and its last-play order, saved albums and artists, playlist order, duplicates, renumbering, rename, delete cascading to entries, name validation, song details surviving storage; saved queue (repeats, shuffle order, replace, clear, position-only saves) and the lyrics cache |
| Playback service | Robolectric | The real `PlaybackService` restores a saved queue paused at its song, position and repeat mode, and saves it on destroy; normalisation, skip silence and crossfade follow setting changes while it runs; media item titles and covers are covered by `Media3PlayerPortTest` |
| Screenshots | Roborazzi on Robolectric (debug variant) | Home, search, library (with Downloads), album page with downloaded badges, player, lyrics, song menus and settings (Sound, Downloads) in light and dark; CI fails on any pixel mismatch against the committed baselines in `app/src/test/screenshots` |

Principles:

- Tests run on the JVM; no emulator is needed for the main suite.
- The fake source is deterministic (stable ids, titles and generated covers), so screenshots are stable across runs.
- A bug fix starts with a failing test.
- Screenshot diffs are reviewed like code. An intentional UI change re-records the baselines with `screenshots.yml`, and they are reviewed and committed with that change.
- Not covered by automated tests yet: real downloads and offline playback, how levelling and the crossfade hand-over
  sound, real stream playback, the player's audio attributes, audio focus and noisy-output behaviour on hardware, the notification's look, playback resumption from a media button, and gesture feel. Those need an on-device check.

## CI pipeline

All automation runs on GitHub Actions.

```mermaid
flowchart LR
    push["push / pull request"] --> ci
    subgraph ci["ci.yml"]
        k["ktlint"] --> u["unit tests"] --> s["screenshot tests"] --> b["assembleDebug"]
    end
    b --> art["artifact: sitara-debug-apk"]
    tag["tag v*"] --> rel["release.yml"]
    rel --> apk["signed APK (if signing secrets exist)"]
    rel --> sums["SHA256SUMS"]
    rel --> gh["GitHub Release"]
    main["push to main"] --> pages["pages.yml"] --> site["GitHub Pages site"]
    any["every push"] --> gl["gitleaks.yml"]
    manual["manual dispatch"] --> shots["screenshots.yml"] --> base["artifact: sitara-screenshot-baselines"]
```

| Workflow | Trigger | Purpose |
| --- | --- | --- |
| `ci.yml` | Pull request & manual dispatch | `ktlint`, all 8 Web JS checks + `bench_parity.mjs` parity check, unit tests (non-desktop + Desktop + Android `:app`), Roborazzi verification (`204` baselines), `assembleDebug`, Desktop JAR, and `macos-15` Rust XCFramework + `SitaraCoreTests` + `Sitara-unsigned.ipa` |
| `end-user-agents.yml` | Pull request, `main`, release & manual dispatch | Autonomous cloud UX persona testing across Desktop (`runDesktopUxAgent`), Web Homepage, Web Studio PWA, Smart TV Web, Android Phone/Tablet/TV emulators, and iOS/iPadOS simulators with governance gate |
| `release.yml` | Tags matching `v*` | Verifies Rust crate tests (`--release` + `--features wasm`), builds Android release APK + WASM bundle + `SHA256SUMS`, creates GitHub Release, then compiles `macos-15` `.ipa`/`.xcframework` and per-OS native Rust JNI + Linux `.deb`, macOS `.dmg`, Windows `.msi`, and Desktop Uber JARs |
| `pages.yml` | Push to `main` & manual dispatch (plus `gh-pages` branch mirror) | Publishes `site/` (Homepage, Web Studio PWA, and Smart TV `site/tv/`) to GitHub Pages, copying in `docs/assets` and `docs/screenshots` |
| `gitleaks.yml` | Pull request & manual dispatch | Scans for committed secrets |
| `device-screens.yml` | Pull request & manual dispatch | Runs API 34 emulator screenshots & performance profile checks |
| `screenshots.yml` | Manual dispatch | Records Roborazzi baselines on the CI runner image and uploads them as an artifact; a maintainer reviews and commits them |

Signing keys never live in the repository. They are provided only as encrypted GitHub Actions secrets; without them the release workflow still produces an unsigned build and says so.

## Pass 2 integrity boundaries

- Room 12 identifies playlist occurrences by generated entry IDs. Add remains unique by song; append, import, queue saves and backup restore preserve ordered repeats. Removal uses the occurrence ID so queued UI actions cannot delete a different row after positions change. Backup format 2 retains repeats and accepts format 1; settings are a separate store, with an explicit partial-restore outcome after a failed settings write.
- Export parses and tags into a temporary file before opening the selected destination. Cache-read and malformed-input failures are retained per song, while destination-write failures end the batch. Lyrics tags and sidecars use one selected source. Filenames reserve both Unicode byte space and collision suffixes.
- Import finish reads its job and rows inside one Room transaction and does not rewrite completed imports. Repeat imports carry review choices by source occurrence; truncated Spotify source disclosure persists through completion.
- The test-only benchmark driver records startup and UI journeys and independently observes Home and Library rendered scroll movements and frame counts. Its fixtures are absent from normal release APKs. Recorded profiles and calibrated thresholds enter the tree only from reviewed CI artifacts; see the pass report for exact evidence and emulator limitations.
