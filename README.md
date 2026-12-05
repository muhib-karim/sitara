<div align="center">

<img src="docs/assets/brand/banner.png" alt="Sitara: Your music, beautifully." width="100%">



<!-- vet-brand-kit:start -->
<p align="center">
  <img src="docs/assets/brand/logo.svg" alt="Sitara logo" width="60" height="60">
</p>

<p align="center">
  <a href="https://muhib-karim.github.io/sitara/"><img src="docs/assets/brand/btn-site.svg" alt="Live Showcase"></a>
  <a href="#install"><img src="docs/assets/brand/btn-quickstart.svg" alt="Build"></a>
  <a href="#features"><img src="docs/assets/brand/btn-features.svg" alt="Features"></a>
</p>
<!-- vet-brand-kit:end -->
<br>

[![CI](https://img.shields.io/github/actions/workflow/status/muhib-karim/sitara/ci.yml?branch=main&label=CI&logo=githubactions&logoColor=white&style=flat-square)](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/muhib-karim/sitara?style=flat-square&color=F5B83D)](https://github.com/muhib-karim/sitara/releases/latest)
[![Licence: GPL-3.0](https://img.shields.io/badge/licence-GPL--3.0-8B7CFF?style=flat-square)](LICENSE)
[![Kotlin 2.4](https://img.shields.io/badge/Kotlin-2.4-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-1.12-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/compose)
[![Media3](https://img.shields.io/badge/Media3-1.10-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/media/media3)
[![minSdk 26](https://img.shields.io/badge/minSdk-26-FF6B9A?style=flat-square&logo=android&logoColor=white)](https://developer.android.com/about/versions/oreo)

**A free, open-source, unofficial YouTube Music client for Android, built around spring physics, glass, artwork colour and lyrics that sing along.**

[Nightly APK](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml?query=branch%3Amain+is%3Asuccess) ·
[Architecture](docs/ARCHITECTURE.md) ·
[Design system](docs/DESIGN.md) ·
[Changelog](CHANGELOG.md)

</div>

---

> [!NOTE]
> Sitara `1.0.0` is the first release candidate: **Phase C is done**. Search YouTube Music, play through a background
> service with a queue you can edit, radio, lyrics from three sources with translation and share cards, an equaliser,
> crossfade and automix on the beat, downloads you can export as tagged files, your own music on the phone, playlist
> imports from YouTube, Spotify and files, scrobbling, Android Auto, a home-screen widget, backups, palettes, QR sharing,
> and the whole app in English and Bangla. Releases are on the
> [Releases](https://github.com/muhib-karim/sitara/releases) page; the owner tags them after a check on a phone.


<!-- vet-poster:start -->
<p align="center">
  <img src="docs/assets/brand/poster.png" alt="Sitara architecture overview" width="100%">
</p>
<!-- vet-poster:end -->

## What’s new in the third 1.0.0 pass

Downloads can now stay within a storage cap you choose in Settings → Downloads: 2, 5, 10 or 25 GB. When finished downloads exceed it, Sitara removes the oldest first; the song playing now is kept, unfinished downloads are left alone, and choosing No cap deletes nothing. The sheet shows the space used, the cap and the song count before you pick. Settings → Downloads also has Download liked songs, off by default: turning it on downloads every like that is missing, a later like downloads itself, and an unlike keeps the file. Song info, from any song's menu, gathers the album, source, last stream format, downloaded size and your play count and last-played date in one sheet, leaving out what Sitara does not know. Up next can shuffle just the songs still to come (the current song and the history stay put) and remove repeated songs in one tap; the pill only shows when it would change something, the count is announced, and Undo restores the exact order and position unless you edited the queue in between. Synced lyrics can be nudged against the song with a Timing row in the lyrics source sheet: half a second at a time, up to five seconds either way, with Reset. The highlighted line and a line tap both follow the shift, and Sitara remembers it. Long-press the Sitara icon for Search, Liked songs and Now Playing; Search and Liked songs replace whatever page was open instead of hiding under it. The sleep timer fades the last eight seconds to silence and pauses once; extending or cancelling it brings the volume straight back, and the fade composes with a crossfade instead of replacing it. Pass 2's safer tagged exports, order-preserving playlist imports, stricter lyric matching and steadier automix remain; see the [Pass 2 report](docs/reports/REPORT_v100.md#pass-2) for verification and remaining phone checks.

## Screenshots

<div align="center">

| Home | Player | Lyrics | Search | Library | Stats | Equaliser |
| :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home_dark.png" alt="Home with mood chips, Quick picks, Listen again and Your likes over the floating glass dock" width="160"> | <img src="docs/screenshots/player_dark.png" alt="Now Playing on the blurred cover: artwork, title, round glass buttons, thick scrubber and controls" width="160"> | <img src="docs/screenshots/lyrics_dark.png" alt="Hero lyrics on the blurred cover: the sung line in white, the others dimmed and blurred, under a compact header" width="160"> | <img src="docs/screenshots/search_dark.png" alt="Search with recent searches and Moods &amp; genres as colour tiles" width="160"> | <img src="docs/screenshots/library_dark.png" alt="Library with Liked songs and Downloads pinned, Your stats, Recently played, kind chips, the order and a grid of playlists" width="160"> | <img src="docs/screenshots/stats_dark.png" alt="Your stats: this week's time listened and plays, a chart of the hours you listen in, and your top songs" width="160"> | <img src="docs/screenshots/equaliser_dark.png" alt="Equaliser with presets, ten band faders and their gains" width="160"> |


| Automix | Share | Preview | Palette | বাংলা | Right to left |
| :---: | :---: | :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/automix_dark.png" alt="Now Playing during an automix blend, the readout saying Automix, 124 to 128 BPM, 8 bars" width="160"> | <img src="docs/screenshots/share_dark.png" alt="The share sheet with an album's QR code, its link, Send link and Share QR image" width="160"> | <img src="docs/screenshots/preview_dark.png" alt="A long-press preview of an album: cover, name, Play, Shuffle, Save, Open, Share and its first songs" width="160"> | <img src="docs/screenshots/palette_indigo_ink_dark.png" alt="Home in the Indigo ink palette, violet accent on ink-tinted surfaces" width="160"> | <img src="docs/screenshots/library_bn_device.png" alt="The Library in Bangla on the API 34 emulator" width="160"> | <img src="docs/screenshots/album_rtl_dark.png" alt="An album page mirrored for a right-to-left language" width="160"> |

<sub>Recorded by the Record screenshots workflow (Roborazzi on Robolectric) from hand-built fixtures shaped like a listener's library; release builds contain no sample data. The Bangla Library is a capture from the Device screens workflow on the API 34 emulator. Light versions and more screens live in docs/screenshots.</sub>

Pass 2 captures also cover [preview actions at 200% text](docs/screenshots/preview_large_text_dark.png) and [sharing at 200% text](docs/screenshots/share_large_text_dark.png).

</div>

## Why Sitara

Existing clients cover the basics well. Sitara aims for the things that make an app feel *finished*:

- **Motion you can feel.** Transitions ride springs. The cover travels from the unified dock to the player on a shared-element spring. Reduced motion uses instant transitions.
- **Colour from the music.** Now Playing and Lyrics sit on the cover itself, blurred across the screen and washed in its colour, shaded only as far as the text needs to stay at 4.5:1. Its vibrant colour accents the stage, the mini player and the open tab. Elsewhere the accent is yours: your wallpaper's (Material You), one of six tuned accents or the playing cover's, and the cover can tint the whole app. Every accent is checked at 4.5:1 on every surface. Pure black removes the wash.
- **Lyrics as the hero.** Large, heavy Inter Display lyrics, a crisp white active line, context dimmed and blurred by distance, and tap-to-seek; scroll away to read ahead and one tap brings you back to the current line. Lyrics come from LRCLIB or YouTube Music, can be translated line by line, and any few lines become a card to share. Transliteration for Bangla, Hindi and Urdu is planned so everyone can sing along.
- **Playback that outlives the screen.** The queue, auto-advance and sleep timer live in the playback service, so the notification, Bluetooth, the home-screen widget and Android Auto keep working when the app is closed. In the car you browse your library, downloads and search.
- **Sound that flows.** Songs play at a similar volume, and can crossfade into each other while albums stay gapless. A 10-band equaliser shapes them, or hands the sound to your phone's own.
- **Offline when you need it.** Download songs, albums and playlists, on Wi-Fi only unless you allow mobile data.
- **Reliable by design.** Stream sources sit behind an interface with automatic fallback, and only the app and system surfaces may control the media session.
- **Accessible from the start.** TalkBack labels, a reduced-motion mode and contrast-checked artwork palettes are part of the design system.
- **Built in the open.** Tests, screenshot verification and lint run on every push.

Planned, not built yet: *Sitara Sync* (end-to-end encrypted sync through storage you own) and per-song sound profiles.

## Features

| Area | Feature | Status |
| --- | --- | :---: |
| **Shell** | One floating glass pill for the mini player and the four tabs, tinted with the cover's accent; it folds into a single row while you scroll on and unfolds when you scroll back or tap the open tab; edge-to-edge layout | ✅ |
| | Home: YouTube Music's own Home, signed out (Quick picks, playlists, new albums, songs, artists; more shelves as you scroll), filtered by its mood chips, with Listen again, Your likes and Jump back in from your library; placeholders while it loads; offline, a Try again card above the YouTube Charts trending list and your shelves | 🧪 |
| | Search: recent searches (kept on the phone, remove one or clear all), YouTube Music's suggestions while typing (your recent searches when it does not answer), Moods & genres as colour tiles that open each mood's page, and the last filter remembered | 🧪 |
| **Library** | Liked songs, saved albums and artists, recently played, stored on the device (Room); a play counts after 30 s heard (or half a short song), pauses and skipped parts left out | 🧪 |
| | Your stats, from Library or Settings: this week, month, year or all time; time listened and plays, the hours you listen in (a chart TalkBack reads as a summary), top songs, artists and albums; Share as an image card over the top song's cover; Pause or Clear listening history in Settings; nothing leaves the phone unless you turn on scrobbling | 🧪 |
| | Scrobbling, opt-in: ListenBrainz with your user token, Last.fm by signing in on last.fm in the browser (only in builds made with a Last.fm API key); now playing, plays that count (over 30 s, half or 4 minutes heard) kept on the phone while offline and each sent once, Send now, Disconnect, library songs only, Pause; tokens encrypted with a Keystore key | 🧪 |
| | Liked songs and Downloads pinned with their counts; playlists, songs, albums, artists or downloads as a grid of covers or a list (kept); ordered by Recently added or A to Z, and for songs and artists also by Recently played or Most played from your play history; 2 × 2 collages for playlists with four covers | 🧪 |
| | Your own playlists: create, rename, delete, drag to reorder, remove songs; Add to playlist from any song or the player | 🧪 |
| | Import playlist: a YouTube or YouTube Music playlist link, a public Spotify playlist or album link (the first 100 songs Spotify shows without an account) or an M3U/CSV file; songs found by title, artist and length, uncertain matches reviewed with their covers (Use this, Other matches, Skip); found / to check / not found counts, Cancel, resume after an interruption without duplicates, a repeat import updates its playlist; up to 2,000 songs | 🧪 |
| | On this phone: the music saved on the phone (with the music permission) and in folders you pick (no permission needed), as songs, albums, artists or folders, in a grid or list and your order; files without tags are named after the file; the same song in two places is listed once; a folder Sitara can no longer read keeps its songs and offers Relink folder | 🧪 |
| | Songs on the phone play, queue, like, join playlists, count in stats, scrobble and find lyrics by their tags like streamed songs; Search lists matching ones first with an On this phone badge, with or without a connection | 🧪 |
| | Export downloads to a folder you pick (Settings → Downloads or Library's Downloads): Opus as `.opus`, AAC as `.m4a`, tagged with title, artist, album, cover and plain lyrics, a `.lrc` beside songs with synced lyrics; exporting again replaces the files | 🧪 |
| | Backup and restore: likes, saved albums and artists, playlists, listening history, each song's volume and lyrics source, and settings in one JSON file saved where you choose; a restore checks the whole file first and changes nothing if it is damaged | 🧪 |
| **Offline** | Download a song from its menu, or Download all on an album, a playlist or Liked songs; downloaded songs play with no connection and carry a badge | 🧪 |
| | Downloads in the Library: progress, waiting for Wi-Fi, failed with retry, cancel and delete; downloads finish in the background with a notification | 🧪 |
| | Settings: Download on Wi-Fi only (on by default), storage used, Remove all downloads | 🧪 |
| **Player** | Mini player in the navigation dock with an accent progress line: tap or swipe up to open, sideways to skip | 🧪 |
| | Shared artwork transition, white play disc and custom timeline | 🧪 |
| | Real covers on every screen, fetched sized to fit their slot and cached in memory and on disk; YouTube video thumbnails cropped square; the generated gradient while loading or offline | 🧪 |
| | Now Playing and the mini player coloured from the cover (accent from its vibrant colour, wash from its main one), highlight contrast at least 4.5:1, fading between songs | 🧪 |
| | The cover blurred behind Now Playing and Lyrics (Android 12+; a stretched low-resolution copy on older phones), with a colour wash, an accent glow and a shade worked out per cover so text stays at 4.5:1 | ✅ |
| | Thick scrubber that grows under the finger and stays, still, on a song that cannot play; round glass shuffle, repeat, like and more buttons; Playing / Lyrics / Up next pager | ✅ |
| | Queue: unique entries, shuffle with order restore, repeat off / all / one | ✅ |
| | Play next and Add to queue from any song; in Up next, drag to reorder (a haptic tick per row), swipe or × to remove with Undo, shuffle the remaining songs, remove repeated songs with an Undo that restores order and position, Save as playlist, and radio's songs in a section of their own behind yours; TalkBack Move up, Move down and Remove | 🧪 |
| | Sleep timer from a sheet: 15 min to 1 h presets, any number of minutes up to 3 h, or the end of this song; +5 or +15 min while it counts; on a monotonic clock | ✅ |
| | Speed 0.5× to 2× and pitch ±6 semitones, set independently from a compact control in Now Playing, for the session; lyrics keep time at any speed | 🧪 |
| | Background playback service: the whole queue is a Media3 playlist; notification and lock screen show title, artist and cover with previous, next and seek, plus Like (filled when liked), Shuffle and Repeat; audio focus, pause when headphones disconnect, headset and Bluetooth buttons; keeps playing when the app is swiped away | 🧪 |
| | The queue, current song and position are saved and come back after the app is closed or killed; a headset play button resumes them | 🧪 |
| **Everywhere** | Android Auto: Recently played, Liked songs, Downloads and Library (playlists, saved albums, saved artists) to browse, covers as a grid and songs as a list, search and voice ("play … on Sitara"), Like and Shuffle on the car's player; downloads play with no connection; a song that can't play says so in words | 🧪 |
| | Home-screen widget, 4 × 1: cover, song, artist, previous, play/pause, next; resized to two rows it adds the heart and a progress line; cover colours (text at 4.5:1) or your wallpaper's; a tap opens Now Playing; Play something resumes your last queue or opens Home; redrawn only on change, nothing while paused | 🧪 |
| | Launcher shortcuts: long-press the icon for Search, Liked songs or Now Playing; a shortcut closes an open detail page or Now Playing so its destination is visible; themed (monochrome) icon on Android 13+ | 🧪 |
| **Sound** | Normalise loudness (on by default): gentle levelling toward −14 LUFS, at most +6 dB, peaks kept under −1 dBFS | 🧪 |
| | Gapless: the next song's stream is looked up while the current one plays, so songs join without inserted silence | 🧪 |
| | Crossfade, Off or 1 to 12 s; songs from one album stay gapless | 🧪 |
| | Automix: tempo, beats and bar lines found in each song's first and last half minute (kept on the phone); blends start on a bar line over 16, 8 or 4 whole bars, the next song joins on an intro bar line within eight seconds, tempos within 8 % are matched and held on the beat, the louder song is brought down; Now Playing shows the tempos and bars | 🧪 |
| | Skip silence (off by default) | 🧪 |
| | Equaliser: 10 bands (31 Hz to 16 kHz, ±12 dB) on faders that fill from 0 dB, preamp, ten presets and your own bands, applied while playing with a limiter against clipping; or the phone's own equaliser where it has one, never both | 🧪 |
| | Volume for this song: −6 to +6 dB, kept with the song | 🧪 |
| **Lyrics** | Synced lyrics from LRCLIB in large heavy type under a compact header (cover, title, artist, Like, More) that follow the song and seek on tap; scrolling by hand pauses following until "Back to current line"; plain lyrics when nothing is synced; cached on the device | 🧪 |
| | Three sources, LRCLIB, KuGou and YouTube Music, asked at once: synced lyrics first, then the closest match; a "Source" chip lists every match (synced or plain, lines, length, first lines) and a pick is kept for the song; with none found, the sources are named and Try again asks them again | 🧪 |
| | Translate (off by default): each line's translation under it, by MyMemory, into the app's language or one you pick; translating, offline, daily limit and errors each say so | 🧪 |
| | Lyric cards: pick one to five lines, choose the blurred cover, the cover's colour or paper white, and share a 1080 × 1350 image | 🧪 |
| | Bangla, Hindi and Urdu lines and cards shape correctly; right-to-left lines start at the right edge | ✅ |
| | LRC and enhanced LRC parsing (offsets, repeated timestamps, word timing) | ✅ |
| **Settings** | Appearance with a live preview: System / Light / Dark, Pure black, wallpaper colours (Android 12+, on by default), seven palettes (an accent with matching surfaces), six accents or From artwork, artwork colours across the app; reduced motion | ✅ |
| | Language: the whole app in English and Bangla; on Android 13+ pick the phone's language, English or বাংলা in Appearance or the system's per-app setting; right-to-left layouts mirror | ✅ |
| **Sharing** | Share a song, album, playlist or artist: a QR code to scan from the screen (Sitara's own encoder), Send link, or a QR card image | ✅ |
| | Long-press an album, playlist or artist for a preview: cover, first songs, Play, Shuffle, Save, Open, Share | 🧪 |
| **Access** | Every main screen checked in CI for named controls, 48 dp targets and headings; screenshots at 200 % text, in Bangla and right to left; predictive back on Now Playing | ✅ |
| **Source** | Live YouTube Music search (songs, albums, artists, playlists) with loading, empty, error and retry states (NewPipeExtractor) | 🧪 |
| | Playback: audio-only stream (opus or m4a) at the quality set for Wi-Fi or mobile data (Auto, High, Normal, Data saver); codec and bitrate shown in Now Playing | 🧪 |
| | Links: paste a YouTube Music, YouTube or youtu.be link into Search, or share it to Sitara, to play that song. Tapping a link opens Sitara once it is allowed under Android's "Open by default" settings | 🧪 |
| | Artist, album and playlist pages with Play all and Shuffle | 🧪 |
| | Radio: Start radio from Up next, and a queue about to run out continues with related songs | 🧪 |
| **Later** | Resolver health checks, Wear OS remote, more translations | Not started |
| **Not supported** | Google account library sync, Cast, listen together, Discord presence (see [PARITY.md](docs/plan/PARITY.md) for why) |: |
| **Phase D** | Animated canvas, transliteration, TV layout, LAN remote control | Planned |

✅ covered by unit or screenshot tests · 🧪 tested on the JVM, awaiting a real-device check

## How it works

- **Playback.** Search, pages, the chart and radio come from YouTube Music through [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor); no account or API key is involved. When a song starts, Sitara resolves an audio-only stream (opus or m4a) on the fly, at the quality set for the network it is on (Wi-Fi or Ethernet, else mobile data), so links never go stale in the queue. If YouTube refuses NewPipe's request, Sitara asks two other YouTube clients (visionOS, then iOS) before giving up; a song that still cannot play says so in Now Playing and the mini player, with Try again and Skip. Playback runs in a Media3 service with a media session: notification, lock screen, Bluetooth and headset controls work with the app closed.
- **Links.** Paste a `music.youtube.com`, `youtube.com/watch` or `youtu.be` link into Search, or share one to Sitara from another app; the song plays as soon as it resolves. A playlist link opens Import playlist instead. Only the video or playlist id is read from the link.
- **Imports.** A playlist link is read page by page through NewPipeExtractor. A file is read once, through Android's file picker, and parsed on the phone. Each import is kept in the on-device database as it goes (the songs read, each lookup's answer, your review choices), so it can stop and resume at any song. Songs without a YouTube link are found with one YouTube Music search each and scored on their normalised title, artist and length.
- **Lyrics.** For the playing song Sitara asks [LRCLIB](https://lrclib.net) by title, artist and length (then a search), first with the title cleaned of video labels and featured artists, then as uploaded, and at the same time reads the song's Lyrics tab on YouTube Music. It shows synced lyrics before plain ones and keeps what each source found on the device. LRCLIB requests carry only the app's name and repository URL.
- **Translation.** Only when Translate is on, the lyrics' distinct lines go to [MyMemory](https://mymemory.translated.net)'s public API (no key or account), at most 500 bytes per request, with the language to translate into. The answer is kept on the device, so a song is translated once per language. Translated by MyMemory is shown with every translation.
- **Lyric cards.** A card is drawn by the app and written as a PNG to its cache, then handed to the app you pick in the share sheet with read access to that file only.
- **Songs on the phone.** With the music permission (Android 13+ asks for music and audio only), Sitara reads the phone's music through Android's MediaStore; a folder you pick through the system's folder picker is read through the Storage Access Framework, which grants that folder alone, kept across restarts. Tags come from MediaStore or the file itself; covers are copied from the files into the app's storage, one per album. Nothing is uploaded, and the files are never changed.
- **Backups.** A backup is written only where you choose, through the system's file picker, as plain JSON you can read. It names its format, a schema version and the app version that wrote it.
- **Exports.** An export copies each whole download out of the cache, rewrites WebM Opus as Ogg Opus (the frames copied, nothing re-encoded) or tags MP4 in place, adds the cover and lyrics from the phone, and writes the file through the folder grant you gave the system's folder picker. Nothing goes over the network.
- **Automix.** With Automix on, Sitara decodes the first and last 30 seconds of the playing song and the next one with Android's own decoders (from the download, the file on the phone, or the stream's byte ranges), finds the tempo, beats and bar lines on the phone, and keeps them in the on-device database. The crossfade player then starts the blend on a bar line, time-stretches the outgoing song to the next song's tempo and nudges it onto the beat while both play.
- **Spotify.** A Spotify link is read from the page Spotify serves for embedding a playlist or album in other sites; it needs no account or key and lists at most 100 songs. Each song is then looked up in YouTube Music like a file's.
- **Downloads.** A download stores the song's audio in an app-private cache through Media3's download manager, resolving a fresh stream URL whenever it starts or resumes. The player always looks in that cache first, so a downloaded song plays with no connection. Downloads wait for Wi-Fi unless you turn off "Download on Wi-Fi only".
- **Sound.** Loudness levelling runs inside the audio pipeline and adjusts gain slowly as a song plays. Crossfade hands the end of a song to a second player while the next one starts; the main player keeps the queue, so skipping, editing Up next and restoring after a restart behave as usual. While a song plays, the stream of the song that follows it is looked up ahead, so the player has it ready at the join (and a skip to it starts at once). Speed and pitch are applied by the player for as long as playback runs; skip silence is Media3's silence-skipping step in the same audio chain. The equaliser runs after the leveller in Sitara's own audio step (a filter per band, a song's volume trim with the preamp, then a limiter); with the phone's equaliser chosen, Sitara's bands stay flat and the phone's equaliser gets the player's audio session.

## Known limits

- MyMemory translates 5,000 characters a day for free per network address, a few songs' worth; after that, Translate says so until the next day.
- Songs on the phone have been indexed on the CI emulator (tiny generated files through MediaStore), not yet on a phone with a real music collection; folders picked through the system's folder picker and a folder whose access was revoked have only been tested on the JVM. Covers come from the files' embedded art.
- A backup holds your library and settings, not the audio: downloads are not in it, and songs on the phone are listed by where they were, so they play after a restore only on the same phone with the same files. Scrobbling sign-ins and picked folders stay out too. A restore replaces the library rather than merging with it.

- No sign-in: there is no YouTube account, so no account library, history sync or personal recommendations.
- Stats count plays from 0.9.5 on: older plays were kept without the time listened. Listening time is time the player was playing, so at 2× speed a minute of listening covers two minutes of the song.
- YouTube may answer with a bot check on some networks (it does on cloud servers, for all three stream clients Sitara tries); search and pages still load, but songs may not play there, and the player says so. Downloads need the same streams.
- YouTube passes on no loudness values through NewPipeExtractor, so levelling measures the sound as it plays rather than knowing a song's loudness in advance; the first seconds of a song can be a little louder or softer.
- Crossfade overlaps by switching to a second player; the hand-over may be audible on some devices.
- Gapless joins rely on the player trimming each format's encoder padding; how YouTube's opus and m4a streams join on real albums has not been checked on a phone yet.
- Speed and pitch reset when playback stops and the service ends; they are not saved.
- Handing the sound to the phone's equaliser relies on that equaliser following Android's audio effect announcements; some vendors' equalisers may not, and it has not been checked on a phone yet. The built-in equaliser's sound has been measured in tests, not yet listened to on a phone.
- A song's volume trim is picked up as the song starts, so its first moment may glide from the previous song's level.
- Covers are cached on the device, and the cache can drop old covers when storage runs low; a downloaded song played offline then shows its generated cover instead.
- Android Auto and the widget have been tested on the JVM, not yet on a car head unit, the Desktop Head Unit or a real launcher. Android Auto may not show covers in browse lists, because the browse items carry web image addresses and Auto asks for content addresses there (the playing song's cover shows either way).
- The widget's progress line moves in 15-second steps, so it can trail the song by up to 15 seconds.
- Imports have been tested on the JVM and in screenshots, not yet with a real playlist on a phone (YouTube refuses the cloud test machines). A large file is looked up one song at a time, so 2,000 songs take several minutes. A Spotify link brings in the first 100 songs Spotify shows without an account; for longer playlists, export a CSV (for example with Exportify) and import it too. Reading Spotify's public page can break when Spotify changes it; the import then says so.
- Stream quality picks from what YouTube offers for a song; YouTube's own bitrates vary, so "High" is usually 128 to 160 kbps. Downloads always take the best stream. A song played from a download shows no codec readout, because the readout comes from looking the stream up.
- Automix reads the first and last half minute of each song once (again over the network for streamed songs) and has been checked on the CI emulator with a generated drum track, not yet listened to on a phone with real music. Without a clear beat (ambient, classical, spoken word) it falls back to a 6-second crossfade.
- Exported files have been read back by tests and by ffprobe on generated files, not yet opened by music apps on a phone. A WebM download that is not Opus (rare) is copied untagged.
- The Bangla translation is complete but has not been reviewed by a native editor yet; text from YouTube Music (shelves, moods) stays as YouTube Music writes it. The language picker needs Android 13; older phones follow the phone's language.
- Performance gates run on the CI emulator with software rendering, so their thresholds are loose; they catch large regressions, not small ones.
- An unofficial client can break when YouTube changes; fixes land in `:source:youtube`.

## Architecture

Sitara is a multi-module Gradle project. Features depend on core modules and on the `:source:api` contracts, never on a concrete source, so the stream backend can be swapped or repaired in one place.

```mermaid
graph TD
    app[":app"]

    subgraph Features
        home[":feature:home"]
        search[":feature:search"]
        library[":feature:library"]
        player[":feature:player"]
        settings[":feature:settings"]
    end

    subgraph Core
        designsystem[":core:designsystem"]
        coreplayer[":core:player"]
        data[":core:data"]
        common[":core:common"]
        model[":core:model"]
    end

    subgraph Sources
        api[":source:api"]
        fake[":source:fake"]
        lyrics[":source:lyrics"]
        youtube[":source:youtube"]
    end

    app --> home & search & library & player & settings
    app --> coreplayer & data & youtube & lyrics & common
    app -. debug and tests .-> fake
    home & search & library & player & settings --> designsystem
    settings --> data
    player --> lyrics
    coreplayer --> api
    fake --> api & lyrics
    youtube --> api
    lyrics --> api
    data --> model
    api --> model
    designsystem --> model
```

More detail, including data flow and the CI pipeline, is in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). The motion, colour and type system is documented in [docs/DESIGN.md](docs/DESIGN.md).

**Stack:** Kotlin 2.4 · Jetpack Compose 1.12 + Material 3 · Media3 1.10 (ExoPlayer, MediaSessionService, downloads) · Haze glass blur · DataStore · Room · NewPipeExtractor + OkHttp · JUnit 4/5, Turbine · Roborazzi on Robolectric.

## Install

**From a release (recommended).** Open the latest release on the [Releases](https://github.com/muhib-karim/sitara/releases)
page and download `sitara-vX.Y.Z.apk` and `SHA256SUMS`. Check the file with `sha256sum -c SHA256SUMS`, then open the
APK on your phone and allow installing from that source when Android asks. Releases can be tracked with Obtainium.

**Nightly builds.** Every green CI run on `main` uploads a debug APK as the `sitara-debug-apk` artifact. Open the latest
successful run on the [Actions](https://github.com/muhib-karim/sitara/actions/workflows/ci.yml?query=branch%3Amain+is%3Asuccess)
page (a GitHub login is required to download artifacts). A debug build has the same app id as a release but another
signature, so one must be uninstalled before the other installs, which deletes its library and downloads.

Requires Android 8.0 (API 26) or newer.

## Build from source

You need **JDK 21** and **Gradle 9.8** on your `PATH`, plus the Android SDK (compile SDK 37).

```sh
git clone https://github.com/muhib-karim/sitara.git
cd sitara
gradle assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/`.

> [!IMPORTANT]
> No Gradle wrapper JAR is committed; the project relies on CI and a locally installed Gradle. Code style is checked with ktlint in CI. Useful tasks:
>
> | Task | What it does |
> | --- | --- |
> | `gradle test` | All unit tests (JVM modules and both Android variants) |
> | `gradle :app:verifyRoborazziDebug` | Compare screenshots with the committed baselines; fails on any mismatch |
> | `gradle :app:recordRoborazziDebug` | Re-record baselines after an intentional UI change (CI does this with the "Record screenshots" workflow) |

## Roadmap

- **Phase A: foundation** (`v0.1.0`). Design system, navigation, player sheet, service-owned queue, lyrics engine, settings, CI with screenshot verification.
- **Phase B: real source** (complete, `0.2.0` to `0.6.0`). Search and browse, links, radio, the on-device library and playlists, a real Home, background playback that survives restarts, synced lyrics, downloads and offline play, loudness levelling and crossfade. Carried over: health checks, local files, import and backup.
- **Phase C: beat the field** (complete, `0.7.0` to `1.0.0`, [plan](docs/plan/PHASE_C_PLAN.md), [parity table](docs/plan/PARITY.md)). Real artwork and an artwork-coloured player first, then gapless playback, speed and a sleep timer, an equaliser, local audio, portable downloads and backup, more lyric sources, automix, widgets, Android Auto and scrobbling, imports and polish.
- **Phase D: premium touches.** Animated canvas, transliteration, Wear OS remote, TV layout, more translations.

Follow progress in the [CHANGELOG](CHANGELOG.md) and on the [issue tracker](https://github.com/muhib-karim/sitara/issues).

## Contributing

Contributions of every size are welcome: bug reports, design feedback, translations and code. Read [CONTRIBUTING.md](CONTRIBUTING.md) to get started and please follow the [Code of Conduct](CODE_OF_CONDUCT.md). Security issues go through [private vulnerability reporting](SECURITY.md), never public issues.

## Disclaimer

Sitara is an unofficial client. It is not affiliated with, endorsed by, or connected to YouTube or Google. All trademarks belong to their respective owners. Sitara does not bundle copyrighted media, does not circumvent DRM and does not offer features that require it. You are responsible for using it in line with the terms that apply to you.

## Licence

Sitara is free software, released under the [GNU General Public License v3.0](LICENSE). You may use, study, share and modify it under the terms of that licence.

<div align="center">
<br>
<img src="docs/assets/icon.svg" alt="" width="56">
<br>
<sub>সিতারা · ستارہ · star</sub>
</div>
