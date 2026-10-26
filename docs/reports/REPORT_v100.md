# v1.0.0 report: the rest of Phase C, first release candidate (pass 1 of 3)

Date: 2026-10-23. Harness: Claude Code · Opus 5.5, pass 1 of 3 (Codex and DeepSeek passes follow). Skills invoked:
writing-plans (the plan, [SITARA100_PLAN.md](../plan/SITARA100_PLAN.md)), code-review (whole pass), plus five parallel
agents for the string extraction. `versionName` is `1.0.0`, `versionCode` 23. **No tag or release was made** (the owner
tags after a check on a phone).

Builds and tests ran locally this time (the owner's override: `./gradlew --no-daemon --max-workers=2`, Xmx2g, Kotlin
daemon 1g, the wrapper local and untracked, `./gradlew --stop` after each run) and in CI on every push. Screenshot
baselines still come only from the Record screenshots workflow on CI's image, each inspected before it was committed.

## Where it started

At 44221ce (v0.10.0) Phase C slices c1 to c4, the backup half of c5, c6 (as p9), c8 (as p6 and p8) and most of c9 (as
p7) were done. This pass did the rest of [PHASE_C_PLAN.md](../plan/PHASE_C_PLAN.md) in order.

## What changed

### c5 remainder: downloads exported as tagged files (`ad35078`, `dee4330`, `58f3447`)

- Pure Kotlin in `:core:data` `export/`: a WebM reader (EBML, Xiph/EBML/fixed lacing, unknown sizes, DiscardPadding),
  `webmOpusToOgg` (Ogg pages with CRC and granules from each packet's TOC, OpusHead from CodecPrivate, OpusTags with
  TITLE/ARTIST/ALBUM/LYRICS and a FLAC picture block), `tagMp4` (an `ilst` in `moov/udta/meta`; `stco`/`co64`, `tfhd`
  base offsets and `tfra` entries moved when `moov` grows before the audio; other items kept), safe file names and
  `.lrc` files with headers added once. No new dependency.
- `readWholeDownload` reads a download from the cache only and refuses one that is partial, cut short or evicted.
- `DownloadExporter`: chosen lyrics source first, synced to `.lrc`, plain into the tag; cover from Coil as JPEG; one
  export at a time on the app's scope; a repeat export replaces its files; two songs of one name both keep a file. UI:
  Export on Library's Downloads header and Settings → Downloads → Export to a folder, through the system folder picker.

### c6: a third lyrics source (`9f953dd`)

KuGou's public lyrics service (no key): search by artist, title and length, a candidate within 3 s whose title
matches, LRC downloaded and its credit lines dropped. Ranked with LRCLIB and YouTube Music; exported lyrics use it too.

### c7: automix (`78e1017`, `372015a`, `b02201e`, `af9b7a5`, `962686f`, `fca1d58`)

- `BeatTracker`: spectral flux of log-compressed 512-point spectra every 128 samples at about 11 kHz, tempo from the
  autocorrelation weighted toward 120 BPM, beats by dynamic programming, a least-squares grid, bar lines from
  low-frequency onsets, confidence from periodicity scaled by onset strength, gated loudness, first and last sound.
- `AutomixPlanner`: blends start on an outgoing bar line over 16, 8 or 4 whole bars (5 to 16 s), end before the
  outgoing song falls silent, start the next song on its first bar line (at most 8 s of intro skipped), stretch the
  outgoing song to the next tempo within 8 % (half and double time count), bring the louder side down (±6 dB); plain
  crossfade without confident beats on both sides.
- `Crossfader` plays the plan: tail armed at the bar line, the next song started at its own bar line, the tail's speed
  set and nudged by beat phase every 250 ms (±3 %), automix gains; every cancel (pause, seek, skip, interruption, queue
  edit before the blend, automix off, release) restores the main volume and the tail's speed.
- `SongAnalyser` decodes the playing song's last 30 s and the next song's first 30 s with `MediaExtractor` and
  `MediaCodec` (from the phone, a download, or the stream's byte ranges), once per song per analyser version, kept in
  Room 10 (`song_beats`, not backed up). Settings → Sound → Automix; Now Playing shows "Automix · 124 → 128 BPM · 8 bars".

### c8: kept

The widget, Android Auto and scrobbling from p6 to p8 are unchanged apart from translated Auto titles, notification
buttons and the playback error.

### c9: public Spotify playlists (`ea9dfb3`)

`:source:spotify` reads a public playlist or album from `open.spotify.com/embed/...` (`__NEXT_DATA__`), no account or
key, at most 100 songs. The import treats its rows like a file's (search, score, review, resumable). Private or
missing lists, a page that changed, and a song link are worded; a list of 100 songs says Spotify may hold more and
points to a CSV export (Exportify's headers were already read).

### c10: finish and polish

- QR codes (`42dd91b`, `bb66760`): Sitara's own encoder (byte mode, versions 1 to 40, all levels, Reed-Solomon, best of
  eight masks), decoded by zxing in tests only. Share on songs (menu), albums, playlists and artists (page header): a
  sheet with the code, Send link and a QR card image.
- Long-press previews (`ef87d37`) for albums, playlists and artists on Home, Search, Library and artist pages.
- Palette presets (`3c8acc9`): seven, each an accent with a surface tone, all at AA in light, dark and pure black.
- Predictive back on Now Playing (`fcaf616`).
- Strings and Bangla (`557b59f`, `1d55407`): about 600 strings and plurals in resources across eight modules, Bangla
  for all of them, `localeConfig` (en, bn), Appearance → Language on Android 13+; headings for section and page titles.
- Accessibility gate (`40226a1`) and screenshots in Bangla, right to left and at 200 % text (`9033ee7`, `34439c0`); the
  200 % Library baseline showed the pinned tiles' names cut short, fixed by stacking them (`efa91b4`).
- Baseline profile and performance gates (`2380923`): `app/src/main/baseline-prof.txt` (the APK carries
  `assets/dexopt/baseline.prof`, checked in a local release build and in Device screens); cold start and scrolling jank
  measured on the minified build after compiling it with its profile, against `tools/perf-thresholds.json`. First
  measurement (Device screens 40013999720): cold start 1,549 ms median (1,413 to 1,733 ms). The emulator renders in
  software, so every frame missed 16 ms (100 % "janky"); the scrolling gate is therefore the 90th percentile frame time
  (`frame_p90_ms`), and the janky share is only recorded.

### Review fixes (`7d9b77f`, `b4cdfbc`, `8a8db18`, `5067c3b`, `21f4150`, `efa91b4`, `a881d3e`)

A code review of the whole pass (code-review skill, high) found, and this pass fixed: an import-order slip that would
have failed ktlint; export holding a song several times in memory (now one buffer, streamed to the file, 160 MB cap,
an out-of-memory song skipped) and stopping the whole export on a file its parsers did not expect (now copied
untagged); automix reading whole downloads to analyse 30 s (now byte ranges), analysing songs skipped past and reading
streams on mobile data (now dropped, and deferred to an unmetered network); the predictive back exit snapping to full
size; a cut-short Spotify list hidden by an unavailable track (the flag is kept with the import, Room 11); KuGou taking
"Love" for "Love Story" or another artist's song; two exports of one name (in another case or kind) sharing an `.lrc`.
The 200 % Library baseline also showed pinned tiles cut short (now stacked) and Import's line ellipsized (shorter copy).

## Tests

- `ExportFormatsTest` (12; test-side Ogg and MP4 readers written from the specifications; outputs also read by ffprobe
  locally), `WholeDownloadTest` (4), `DownloadExporterTest` (9), `ExportInteractionTest` (4) and Library export cases.
- `KugouLyricsProviderTest` (8), a three-source ranking case in `LyricsSourcesTest`.
- `BeatTrackerTest` (13) on synthesised annotated drum patterns (85 to 174 BPM, swing, noise, a silent intro, a
  beatless pad). **Measured tolerance:** worst tempo error 0.00 %, mean beat offset 6.4 ms, worst 13 ms; asserted
  within 2 % and 35 ms (F-measure ≥ 0.9), bar lines within 35 ms. `AutomixPlannerTest` (14), `CrossfaderTest` (12, mocked
  players in virtual time: hand-over points, fallbacks, beat sync, and no attenuation or stretch left behind after
  pause, seek, skip, interruption, automix off or a queue edit), `SongAnalyserTest` (5), `SongBeatsStoreTest` (4,
  including opening a version 9 database), `PlaybackServiceTest` and `AutomixSettingTest`.
- `SpotifyTest` (8), Spotify cases in `PlaylistImporterTest`, `PlaylistImportsTest` and `SharedRequestTest`.
- `QrCodeTest` (6, versions 1 to 40 decoded by zxing), `ShareLinksTest`, `ShareInteractionTest`,
  `PreviewInteractionTest`, `ThemeContractTest` (palettes), `PaletteSettingTest`, `PlayerBackTest` (3, through the
  activity's back dispatcher).
- `TranslationsTest` (every English string has a Bangla one with the same arguments; no `Text("…")` literal outside
  the resources) and `AccessibilityGateTest` (13 screens and pages, 40 to 230 controls each).
- Device screens (API 34 emulator): `AutomixCheckActivity` decodes a generated 126 BPM drum track through the platform
  decoder; the run of `fca1d58` found 126.0 BPM at both ends, the first bar line at 393 ms against 400 ms marked. Four
  screens captured with the app in Bangla (Android draws the titles whole; Robolectric breaks some Bangla words in
  large titles, noted in `ScreenshotTest`). Performance gates on the minified build.
- Full local suite green before each push of code; CI and Device screens per push, see below.

## CI

Each push ran CI, Secret scan and Device screens; screenshot baselines came from Record screenshots runs 39992885640,
39997316880, 39998728395, 40000829891, 40004330488, 40007870221, 40010671274 and 40014002674, each inspected.

- Green along the way: CI 40005181553 and Device screens 40005181496 at `0d3ee2a` (export, KuGou, automix, Spotify,
  share, previews, palettes, predictive back); Device screens 39992874862 at `58f3447`, 39998724701 at `ea9dfb3`.
- Red runs, each fixed in the next push: screenshot baselines stale by design until recorded (CI at `58f3447`,
  `fca1d58`, `ea9dfb3`, `70817b9`, `fcaf616`, `1d55407`, `efa91b4`, `21f4150`); the ktlint import order at `efa91b4`
  (`7d9b77f`); Device screens at `1d55407` (the Bangla Now Playing pass looked for the English label) and at `21f4150`
  (the jank share is 100 % on the software-rendered emulator; the gate now uses the 90th percentile frame time).
- Device screens runs cancelled by newer pushes are not listed.
- **Green on `5f22deb`** (all code, baselines and docs of this pass): CI 40019706248, Secret scan 40019705886, Device
  screens 40019705866 (automix check passed; Bangla captures; performance gate passed with cold start 1,323 ms median
  and a 90th percentile frame time of 150 ms against limits of 3,500 ms and 250 ms). The commit that records these runs
  is checked by its own runs, named in the pass's closing line.

## Not verified

- **Exports on a phone**: a real download's WebM or MP4 from YouTube, opening the files in other music apps and on a
  computer, a large export (hundreds of songs) and the app closed mid-export (the export stops; files written stay),
  cloud and SD-card folders through the folder picker.
- **Automix by ear**: real music (live drums, tempo changes, songs without a clear downbeat), the time-stretch quality
  of Media3's Sonic at ±8 %, how the beat nudging sounds, the data used to read the ends of streamed songs, CPU on a
  low-end phone. The analysis is checked on synthetic fixtures and one generated track on the emulator.
- **KuGou** from a home or mobile network over time (the service can change or rate-limit); how often its match is
  right for non-Chinese catalogues.
- **Spotify** links from the Spotify app's share sheet on a phone; how long the embed page keeps its shape.
- **QR codes** scanned by a phone camera from the screen and from the shared image (zxing decodes them in tests).
- **Bangla** reviewed by a native editor; TalkBack in Bangla; the per-app language picker on Android 13 to 16 phones.
- **Predictive back** with a real gesture on Android 14+ (tests drive the dispatcher).
- **Performance**: a real low-end phone's start time and jank are not measured. Pass 2 below replaces the
  handwritten profile and loose emulator thresholds with recorded journeys and measured calibration.
- Everything on the earlier reports' "Not verified" lists still stands (p1 to p10).

## Not supported (in PARITY.md)

Google account library sync (signing in to a Google account inside an unofficial client), Cast (Google's closed Cast
SDK), listen together (needs a server), Discord presence (a signed-in user token). Wear is not built yet.


## Pass 2

The committed [requirement review](REVIEW_v100_P2.md) identified gaps in export integrity, playlist occurrences, translation limits, automix transport timing, resumable imports, accessibility and recorded performance evidence. Version remains 1.0.0 (23); no tag or release is authorized.

Implemented repairs:

- Export staging validates complete containers before touching destination files, retains typed per-song skip reasons, bounds Unicode filenames with collision suffixes, selects one lyrics source for tags and sidecars, and removes stale matching sidecars on repeat exports without synced lyrics. Destination errors remain distinct from cache eviction. Settings lists skipped songs and the shell announces completion.
- Room 12 gives playlist occurrences stable IDs. Append, imports, queue saves and backup format 2 preserve repeated songs; format 1 remains readable. Library restoration followed by a settings-write failure reports the partial outcome accurately.
- KuGou matches a credited artist exactly after normalization. MyMemory requests stay within 500 UTF-8 bytes, with long lines reconstructed after translation.
- Import completion reads progress and identity inside one transaction, ignores late review mutations, and retains ordered source-occurrence decisions when repeating an import. A real on-disk reopen test covers pending rows, candidates, choices and Spotify truncation. Spotify playlist/album VIEW links use a separate validated host/path filter.
- Preview Save, unavailable states, scrollable large-text actions, QR writer lifetime/errors, song menu accessibility and album headings, localized local groups/artist sharing, plural-branch validation, and cancelled-back animation complete the reviewed UI gaps.

- Automix chooses a fresh supported whole-bar window after both transports are ready, restarts a plain envelope after buffering, and refuses beat claims for incompatible tempos. All user seeks and queue/settings changes cancel the active generation. Processing-aware residual gains include normalization, trim and equalizer/limiter effects; analysis reuse survives memory eviction, with cancellation and bounded remote/codec reads.
- A descriptor-preserving, non-debuggable profile recorder exercises real startup and production Home, player, Library and Search UI. Timings use a separate fully optimized/obfuscated benchmark target. Official AGP profile tooling decodes the normal release APK and verifies representative startup/Home/Library methods survived packaging. Performance gates require five cold starts and separately observed Home/Library rendered scroll movements and frame counts, with environment provenance matching calibration.

Local verification: the full suite passed **1,228 tests in 125 suites**, with zero failures, errors or skips; debug assembly passed. This includes app 453, data 145, player 278, model 50, lyrics 84 and Spotify 8. Lint and all 39 Python tests passed. Benchmark, profile-recorder and normal release builds passed; official profile tooling decoded the packaged release profile with strict DEX checks. Independent metadata reading and decoding checked Opus, conventional MP4 and fragmented MP4 export fixtures. Review-driven regressions cover stable-ID rapid removal, preparation-time fade advancement, rebuffer phase loss, incompatible tempos, profile descriptor portability/environment provenance, and stale sidecars on repeat exports.

Screenshot recording 40249356913 succeeded on `6582665`; ten changed/new images were reviewed, covering song album details, unavailable previews, large text, Bangla and RTL. Inspection found that preview fixtures omitted the new Save action; the ordinary/large-text/RTL fixtures and accessibility gate now include it (194 screenshot and 19 accessibility tests passed locally). Follow-up recording 40250229537 succeeded on `3f68401`; the three Save previews were reviewed in ordinary, 200% text and RTL layouts, imported, and the README preview plus large-text images refreshed.

The first two profile runs exposed an instrumentation assumption: Compose suppresses accessibility events for UI Automator. The driver now checks vertical displacement of uniquely labelled visible text inside each destination after physical gestures, rejecting stationary, ambiguous or unrelated content changes. It retains before/scrolled/after screenshots, hierarchies and per-gesture coordinate evidence; host regressions cover the verifier.

CI 40251348395 passed on `b1d7cc4`, including unit tests, recorded screenshot comparison and debug assembly. Recording 40250923248 verified all 12 Home movements, then exposed a stale accessibility node during navigation; the recorder now resolves navigation selectors at action time and still requires each production destination. Recording 40251348007 then exposed transient node replacement while reading Library positions; complete snapshot reads now retry up to five times and never accept partial data. Final-head CI/Secret scan/Device screens remain the delivery gate. Earlier Device screens runs rejected uncalibrated limits; the gate remains enabled with the measured ceilings below.

Earlier real-phone and live-service limitations still apply. CI fixtures and synthetic audio do not establish audible quality on real music, live provider reliability, native-language editorial review or real-phone performance.

Recorded profile 40251883053 succeeded on `8e15209`. Its 2,782 exact source-name rules were imported unchanged after reviewing Home/Library before-and-after captures, Now Playing and Search. The independent optimized target verified 12 movements per list with 353 Home and 356 Library frames. The workflow rebuilt the normal obfuscated release with the recorded file and strictly decoded its packaged profile; `release-profile-coverage.json` proves recorded startup, Home and Library methods survived. These are offline API 34 emulator journeys, not phone measurements.

Performance calibration uses three successful measurements of the recorded-profile revision `600825c`: runs 40254420441, 40254423993 and 40254899866. All have identical API 34 image, ABI, display, renderer and offline-state metadata, five valid cold starts and 12 observed movements per list. Cold-start medians were 1,585/1,755/1,596 ms; Home p90 was 150/150/150 ms and Library p90 was 200/200/150 ms. The generated worst-plus-30% ceilings are **2,282 ms cold start, 195 ms Home p90 and 260 ms Library p90**; all three pass the calibrated checker. Run 40254422358 was excluded because retained screenshots/logcat prove a Pixel Launcher ANR dialog covered successfully launched Sitara; it has no usable scrolling sample. The measurement driver uses an acknowledged shell launch and retains missing-destination screenshots/hierarchy/logcat. These emulator gates do not claim 60 fps or real-phone performance.

The first full pass-2 device run decoded both regions at 126 BPM but timed out without a claimed beat overlap. Retained real-position traces showed that repeated seek preparation paused the incoming clock while the outgoing kept advancing. The initial residual-seek compensation passed fixed-delay tests but a subsequent device trace exposed variable seek latency and repeated incoming rewinds. A new variable-delay regression reproduced the failure. Alignment now selects the nearest progressed intro downbeat, seeks at most once, and steers the outgoing clock within the existing 3% correction bound while incoming remains muted. Each retry requires a later outgoing bar; unchanged 25 ms position checks, the 8-second intro cap, three attempts, 10-second budget and full-bar fit still gate the claim. All 32 focused crossfader tests and the updated full 1,228-test/debug-build gate pass; updated device evidence is pending. A scoped independent review also found an outgoing-buffering boundary gap: an unavailable tail now ends the blend and restores incoming volume rather than publishing a beat claim. Both new advancing-transport regressions failed before their repairs, then the full 1,227-test/debug-build gate passed. The debug check allows the production alignment budget plus sampling time, and CI polls for its result instead of relying on a fixed cold-start delay. Actual updated device acceptance remains required.

Focused real-transport verification **40260046351** passed on `4b5e5ab`: both decoded regions were approximately 126 BPM and the production crossfader produced **100 ready overlap samples, maximum phase error 0.0439 beats** (limit 0.10). Debug-only event tracing records the seek, readiness and speed changes; no production change followed the earlier fallback run. Independent review confirmed the accepted second boundary (3 ms outgoing lateness, approximately 18 ms incoming residual), bounded correction and a fitting four-bar window, with no required remaining source finding. An earlier cold run exhausted its permitted correction window and safely fell back; this is not proof of universal beat alignment. These samples cover about two seconds of transport overlap, not acoustic output or the complete real-device fade. Full device delivery evidence follows below; the final revision remains subject to the same workflow gates.

Delivery verification on `4b5e5abe7077e50c24b09090034f5114d5026212`: [CI 40260044091](https://github.com/muhib-karim/sitara/actions/runs/40260044091), [Secret scan 40260044099](https://github.com/muhib-karim/sitara/actions/runs/40260044099) and [Device screens 40260044122](https://github.com/muhib-karim/sitara/actions/runs/40260044122) passed. The full device run independently measured 100 ready automix samples with maximum phase error **0.0486 beats**, drew the minified widget in **501 ms**, recorded the complete profile journey and verified packaged startup/Home/Library methods. Five cold launches had a **1,459 ms median**; Home and Library each demonstrated 12 scroll movements, with **150/200 ms p90** over **357/358 frames**. The calibrated performance checker passes unchanged.

The workflow's `sitara-candidate-apk` artifact is a minified, test-key-signed APK for `app.sitara.music`, version **1.0.0 (23)**, min SDK 26 and target SDK 36. Android's signature verifier accepts its v2 signature. SHA-256: `d819d1454508148dc3088c0ceab137e8d5cef941b465a10a9b454f86444fd481`. This is an installable review candidate, not an owner-key release; no tag or release was created.

Final artifact inspection rejected one Home image because a Pixel Launcher ANR dialog appeared after its earlier readiness snapshot. The other inspected player, Bangla Library, local-audio, Settings and minified-widget captures were unobstructed. The capture script now prioritizes ANR dismissal over ready nodes behind a dialog, removes the prior XML before every dump, re-reads the hierarchy after taking each image, rejects failed or stale dumps, and publishes only an unobstructed image of the expected destination, with bounded retries. Four regressions failed before these corrections; all **43 host tests** now pass. The rejected Home image was not copied into the README. Final-main CI, Secret scan and Device screens must all pass after this capture correction and evidence commit; their runs identify the final delivered revision.

## Pass 3

DeepSeek V4.1 Flash took the pass-2 candidate through seven of the eight items in
[PLAN_v100_P3.md](../plan/PLAN_v100_P3.md). Version remains 1.0.0 (23); no tag or release was created.

- Download storage cap (`9d88df3`): a pure oldest-first eviction decision in `core/model`, a 2/5/10/25 GB cap in
  `SettingsCodec`, service-backed deletion that keeps the current song and unfinished downloads, enforcement after the
  restored queue is ready, and a Settings sheet with used space, cap and song count.
- Download liked songs (`cd4a06b`): opt-in, round-tripped and off by default; `LikedDownloads` backfills missing likes,
  follows later likes, skips local and already-downloaded songs, remembers failures and never deletes on unlike.
- Song info (`37d1550`): a pure `trackFacts` model words album, source, last stream format, downloaded bytes and play
  history instead of showing blanks, behind an accessible song-menu row.
- Up-next shuffle and dedupe (`38c0cca`): the current song and history stay fixed, listener and radio tails shuffle
  separately, dedupe keeps the first copy, and a guarded one-step Undo restores order and position only while the queue
  is unchanged.
- Lyric timing offset (`3799307`, CI brace fix `79b7b9b`): a global ±5 s offset saved as `lyrics_offset_ms`, applied to
  the sung line, line taps and karaoke sweeps, with −0.5 s, +0.5 s and Reset in the Timing row for synced lyrics only.
- Launcher shortcuts (`9d2984d`): Search, Liked songs and Now Playing with explicit intents and EN/BN labels, pure
  action mapping, conflated routing that closes Now Playing and replaces open details, and manifest/icon/XML tests.
- Sleep fade (this commit): a shared `SleepGain` and per-player `PlayerGain` multiply the last eight seconds of fade by
  any crossfade, so one writer owns each player's volume. `SleepTimer` ticks at 50 ms only inside the fade while the
  public `Counting` state still changes once a second; starting, extending, cancelling and end-of-track restore 1,
  expiry fades to 0, pauses once and unmutes, and the engine and service share the same gain. Tests cover the curve,
  monotonicity, 50 ms granularity, state cadence, gain composition and clamping, pause/unmute order, Media3 volume
  writes and both sides of a crossfader blend.

Playlist export to M3U8/CSV (item 4) is the one planned item not shipped in this pass: it adds a new Export pill,
format sheet and screenshot baselines that require a Record run, and this round is not allowed to push or record.

The required `./gradlew --no-daemon --max-workers=2 assembleDebug testDebugUnitTest` gate passed. All module unit-test
results on disk total **1,318 tests with zero failures, errors or skips**. Item 8 changes no phone screen, so no screenshot
baseline changed; existing baselines were not re-recorded. Device checks remain for the owner.
