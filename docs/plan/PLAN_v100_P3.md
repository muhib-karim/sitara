# Sitara 1.0.0 extension plan (pass 3)

> For agentic workers: execute one numbered item per round, tests first (red, green, commit). Each item is a working
> step on `main`: local unit/debug suite green, screenshots re-recorded only where the item says so, secret scan clean,
> `PROJECT_BRAIN.md` updated. No tag, no release, no push in this pass.

**Goal:** extend the 1.0.0 candidate with the highest-value gaps left after passes 1 and 2: real download storage
management, automatic offline music for likes, facts about a song, playlist portability, stronger queue tools, lyric
timing correction, launcher shortcuts, and a sleep timer that fades out instead of cutting the music. Each item either
closes a row in [PARITY.md](PARITY.md) or removes a rough edge a listener would meet in the first week.

**Baseline:** pass-2 head. All 1.0.0 slices (c1-c10) are on `main`; 1,228 local tests and 43 host tests pass. Keep the
existing architecture: pure decisions in `core/*` with JVM tests, thin Android glue in `app/` with Robolectric or
fixture tests, UI in `feature/*` with Roborazzi baselines.

**Constraints:** original code and art only; GPL-3.0; no new runtime dependencies; version stays 1.0.0; no accounts,
Cast, Wear, Discord or other "Not supported" rows become claims; no API-key-shaped literals in code or fixtures.

## Screenshot policy

- Prefer new cases or changes behind an existing entry. Do not re-record a baseline for an item that does not change
  that screen.
- Items 1, 2 change `settings_downloads` (new Storage row/cap sheet and the liked-songs switch). Item 3 changes
  `song_actions` and `song_actions_downloaded` and adds `song_info`. Item 4 adds a pill to `user_playlist` and a
  `playlist_export` sheet. Item 5 changes `up_next`. Item 6 adds `lyrics_offset` to the source sheet. Items 7 and 8 do
  not change a phone screen.
- Re-record with the repository workflow, inspect every changed PNG at 100 %, and list the intentional changes in the
  commit body. A missing baseline is a failure, not an approval.

## Where the plan starts (read before changing code)

| Area | Current shape | What this pass changes |
|---|---|---|
| Downloads | `SongDownloads` caches whole songs, sorts completed ones by Media3 `startTimeMs`, has no cap or downloaded-at field | Item 1 adds a cap and deterministic oldest-first eviction on top of `startTimeMs` |
| Likes | `setLiked` only writes the library; downloads are manual | Item 2 optionally mirrors likes into downloads and backfills once |
| Song actions | Like, play next, queue, playlist, download, share | Item 3 adds Info with facts that are already available |
| Playlists | Import M3U/CSV, share a link, reorder; no file export | Item 4 adds the inverse writer and SAF save flow |
| Up next | Add, remove with Undo, drag, radio section, save | Item 5 adds shuffle-remaining and remove-duplicates |
| Lyrics | Synced sources, translation, cards; no timing correction | Item 6 persists a per-track-independent ±5 s offset |
| Launch | Launcher icon opens Home; widget can open Now Playing | Item 7 adds static Search, Liked songs and Now Playing shortcuts |
| Sleep | Pauses at a deadline or track end; no fade | Item 8 fades the last 8 s through the same gain path as crossfade |

## 1. Download storage cap with oldest-first eviction

**Why:** [PARITY.md](PARITY.md) still says downloads have "no storage cap yet", so a listener on a small phone can fill
the disk. A cap must never silently delete a song the listener is playing.

**Files:**
- `core/model/src/main/kotlin/app/sitara/music/core/model/Playback.kt`: add `DownloadCap` (`OFF`, `GB2`, `GB5`,
  `GB10`, `GB25`) with `bytes: Long?`, and `SitaraSettings.downloadCap = DownloadCap.OFF`.
- `core/model/src/main/kotlin/app/sitara/music/core/model/Downloads.kt`: pure `DownloadBudget` / `evictionPlan`
  accepting completed `SongDownload`s, a cap, and a protected track id. It returns the ids and bytes to remove, oldest
  `startTimeMs` first, and never an incomplete or unknown-size entry. Expose `usedBytes`.
- `core/player/src/main/kotlin/app/sitara/music/core/player/SongDownloads.kt`: `suspend fun enforceCap(capBytes: Long?,
  protectedTrackId: String?)` that asks `DownloadService` to remove the planned ids, then refreshes `songs`. No new
  constructor parameter.
- `core/data/src/main/kotlin/app/sitara/music/core/data/SettingsCodec.kt`: `DOWNLOAD_CAP` key, corrupt/unknown values
  fall back to `OFF`, and `SettingsCodecTest` coverage.
- `app/src/main/kotlin/app/sitara/music/AppViewModel.kt`: trigger enforcement when the completed set changes or the
  cap changes, protected id = the engine's current track. Runs in `viewModelScope`, never blocks playback.
- `feature/settings/src/main/kotlin/app/sitara/music/feature/settings/SettingsScreen.kt` and strings: the Downloads
  storage card becomes tappable and opens a cap sheet with "Used X of Y · N songs", the choices, and the sentence
  "When the cap is reached, the oldest downloads are removed first." The currently playing song is kept.

**Tests:**
- `core/model` `DownloadCapTest`: `offKeepsEverything`, `oldestRemovedUntilUnderCap`, `protectedSongIsKept`,
  `incompleteDownloadsAreIgnored`, `underCapIsNoop`, `unknownSizeIsNeverEvicted`, `zeroOrNegativeCapIsTreatedAsOff`.
- `core/data` `SettingsCodecTest`: every cap round-trips; blank/garbage defaults to `OFF`.
- `app` `DownloadCapInteractionTest` (Robolectric, fake downloads): opening the sheet shows used and cap; choosing 2 GB
  writes settings; the confirm-free explanatory copy is reachable; TalkBack names each choice.
- Screenshot: new `download_cap` sheet; update `settings_downloads`. Both dark/light if that screen has both.

**Done when:** a downloaded library larger than the selected cap is reduced to at most the cap, oldest first, the
current song survives, and switching the cap off deletes nothing.

## 2. Auto-download liked songs (opt-in)

**Why:** a like is the listener's strongest signal, but it is still only a database row. Automatic offline copies make
the library useful on a train without turning downloads into a surprise.

**Files:**
- `core/model/.../Playback.kt`: `SitaraSettings.downloadLikedSongs: Boolean = false`.
- `core/data/.../SettingsCodec.kt`: `DOWNLOAD_LIKED` key with default-false tests.
- `core/data/.../library/LibraryRepositories.kt`: add `LikedSongsRepository.allIds()` or reuse the exposed flow; no
  schema change.
- `app/src/main/kotlin/app/sitara/music/AppViewModel.kt`: make `setLiked` a block that writes the like, then, when the
  setting is on and the track is likeable, calls a new `syncLikedDownloads()`.
  - On like: queue the one track if it is not local, not already downloaded, and not already queued.
  - On unlike: leave the file; the listener may still want it offline. Document this in the sheet.
  - On enabling the switch: backfill every liked song that is missing, in one pass with a dedupe set; no repeated
    commits for a large library.
- `feature/settings/.../SettingsScreen.kt` + strings: a "Download liked songs" switch under Downloads, subtitle
  "New likes download automatically. Unlike does not remove the file."

**Tests:**
- `app` `LikedDownloadsTest` against a fake `SongDownloads` gateway: `likeDownloadsWhenEnabled`, `unlikeDoesNotRemove`,
  `disabledLikeDoesNotDownload`, `localSongsAreSkipped`, `alreadyDownloadedIsSkipped`, `enablingBackfillsEveryMissingLike`,
  `backfillDeduplicates`.
- `SettingsCodecTest`: default and round-trip.
- `DownloadCapInteractionTest` or a new `LikedDownloadInteractionTest`: toggling updates the row and settings; the
  backfill state is visible as a count, not a spinner that never ends.

**Done when:** the switch is off by default, turning it on downloads missing likes once, and a later like is downloaded
without a second tap.

## 3. Song info sheet

**Why:** listeners ask "what is this, where did it come from, how big is it, how often have I played it?" Today that
answer is spread across screens or absent.

**Files:**
- `feature/library/src/main/kotlin/app/sitara/music/feature/library/TrackInfoSheet.kt`: new `TrackInfoSheet` and a
  `TrackFacts` data class (`title`, `artist`, `album`, `source`, `format`, `size`, `plays`, `lastPlayed`). All labels
  are passed in, so the sheet has no repository knowledge.
- `feature/library/.../SongSheets.kt`: add `onInfo: () -> Unit` to `SongActions`, an Info row with
  `SitaraIcons.Info` (add the icon in `core/designsystem/.../SitaraIcons.kt` if absent), tag `song-info`.
- `app/src/main/kotlin/app/sitara/music/SitaraShell.kt`: wire Info to the sheet, assembling facts from the track,
  `FormatRecordingResolver`, `SongDownload.bytes`, and `PlayHistoryRepository.counts`.
- Strings for "Song info", "Source", "Format", "Size", "Plays", "Last played", values for remote, local, downloaded,
  and "Not played yet".

**Tests:**
- `feature/library` pure `TrackFactsTest`: remote song shows the service and format; local song shows "On this phone"
  and no size; downloaded song shows size; plays/last played formatting; unknown values are omitted rather than "null".
- `app` `SongInfoInteractionTest`: every entry point opens the sheet; the row is reachable by TalkBack; Back closes;
  missing facts hide their rows.
- Screenshots: `song_actions`, `song_actions_downloaded` and the new `song_info`.

**Done when:** Info is reachable from the song sheet in every list, and no row says "null" or a raw byte count.

## 4. Playlist export to M3U8 and CSV

**Why:** import exists, export does not. A library you cannot take out is a lock-in, and the parsers already define the
format precisely enough to round-trip.

**Files:**
- `core/data/src/main/kotlin/app/sitara/music/core/data/export/PlaylistFileWriter.kt`: `playlistM3u(name, tracks)` and
  `playlistCsv(name, tracks)`. Remote tracks use `Track.shareTarget()`; local tracks leave the link blank but keep
  title/artist/album/duration. Escape quotes, commas and newlines in CSV; write `#EXTM3U` and `#EXTINF` per entry.
- `core/data/src/test/.../PlaylistFileWriterTest.kt`: round-trip through `parsePlaylistFile` for `.m3u8` and `.csv`;
  repeated songs preserved in order; Bangla/Hindi/emoji names; comma/quote/newline; local songs survive as entries
  without a URL; empty playlist writes a valid header.
- `app/src/main/kotlin/app/sitara/music/PlaylistExports.kt`: a small injectable document writer around SAF so the
  writer is testable. Use `CreateDocument("audio/x-mpegurl")` and `CreateDocument("text/csv")` with a suggested name.
- `feature/library/.../DetailScreen.kt`: an Export pill on the user-playlist header, opening a small format sheet
  (`playlist_export`) with M3U8 and CSV; progress, success and a worded failure with Try again.
- `app/src/main/kotlin/app/sitara/music/SitaraShell.kt`: launchers and result handling.

**Tests:**
- `app` `PlaylistExportTest`: M3U8/CSV content staged to a fake folder; filename sanitisation; cancellation writes
  nothing; failure leaves no half file; repeated taps do not create two writers.
- `app` `ExportInteractionTest` extension: Export pill visible only on user playlists; sheet choices; success snackbar;
  failure retry.
- Screenshots: new `playlist_export`; update `user_playlist` for the pill.

**Done when:** a user playlist exports to both formats and re-imports with the same songs in the same order.

## 5. Up-next tools: shuffle remaining and remove duplicates

**Why:** a 500-song queue is common after "play all"; the current sheet can only reorder and remove one row at a time.
These two operations are pure queue algebra and safe to test exhaustively.

**Files:**
- `core/player/src/main/kotlin/app/sitara/music/core/player/QueueState.kt`:
  - `shuffleUpNext(random)`: keep the current entry and the history prefix, shuffle only the tail, set `shuffled`;
    no-op for fewer than two tail entries.
  - `dedupeUpNext()`: keep the current entry and the first occurrence of each track id in the tail, return the removed
    entries for Undo. Never touch history.
- `core/player/.../PlaybackEngine.kt`: wrappers that publish and mirror to `PlayerPort`, using a full `setQueue` for
  dedupe so indices and the current position stay exact. Keep one snapshot for Undo and restore it via `setQueue`
  plus `seekTo`.
- `feature/player/.../PlayerUiState.kt`: `shuffleUpNext`, `dedupeUpNext`, `undoDedupe`; `UpNextPage.kt`: two text
  actions in the header, disabled when they cannot change anything, and the existing Undo affordance reused.
- `app/.../AppViewModel.kt`: delegate to the engine.
- Strings: "Shuffle remaining", "Remove duplicates", "Removed N duplicates", "Undo".

**Tests:**
- `core/player` `QueueToolsTest`: tail-only shuffle (prefix and current unchanged, order deterministic with a fixed
  random), `oneItemNoop`, `emptyNoop`, `dedupeKeepsCurrent`, `dedupeKeepsFirstOccurrence`, `dedupeIgnoresHistory`,
  `dedupeReportsRemovedCount`, `undoRestoresExactOrderAndPosition`.
- `PlaybackEngineTest`: port calls and position preserved; undo only covers the last operation.
- `app` `UpNextToolsTest` (Robolectric): actions disabled/enabled, count text, Undo path.
- Screenshot: `up_next` (new header actions).

**Done when:** shuffle never moves the playing song or the history, and dedupe can always be undone exactly.

## 6. Lyric timing offset

**Why:** a synced file can be half a second early or late, which makes karaoke feel broken even when the lyrics are
right. Every serious player offers a nudge; this one should too, and it should remember the choice.

**Files:**
- `source/lyrics/.../LyricsCursor.kt`: add `offsetPosition(positionMs, offsetMs)` and make the callers use it; keep
  the binary-search cursor unchanged so its tests stay meaningful.
- `core/model/.../Playback.kt`: `SitaraSettings.lyricsOffsetMs = 0L`, clamped to ±5,000 ms in `SettingsCodec`.
- `core/data/.../SettingsCodec.kt`: `LYRICS_OFFSET` key; tests for parsing, clamping and corrupt input.
- `feature/player/.../PlayerUiState.kt`: `lyricsOffsetMs`; `PlayerContent.kt` passes
  `LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)` to the active-line and karaoke paths, and line
  taps seek to `line.startMs - offset`.
- `feature/player/.../LyricsToolbar.kt`: a "Timing" section in the existing source sheet with −0.5 s, +0.5 s, Reset,
  and the current offset ("+1.0 s"); the offset applies to synced lyrics only and the section is absent for plain
  lyrics.
- `app/.../AppViewModel.kt`: write the setting; no per-song state.

**Tests:**
- `source/lyrics` `LyricsCursorTest`: positive offset activates the previous line at a boundary, negative activates the
  next, zero is unchanged, line tap inverse maps exactly, clamped at 0.
- `core/data` `SettingsCodecTest` for offset.
- `feature/player` `LyricsOffsetTest` (Robolectric): buttons change the displayed offset and persist; reset returns to
  0; unsynced lyrics hide Timing.
- Screenshot: new `lyrics_offset` source-sheet state.

**Done when:** the highlighted line, karaoke sweep and line-tap seek all use the same offset, and the choice survives a
restart.

## 7. Launcher shortcuts and a themed icon check

**Why:** search, liked songs and Now Playing are three taps away from the launcher. Static shortcuts are cheap, work
offline, and are expected on Android 7.1+.

**Files:**
- `app/src/main/res/xml/shortcuts.xml`: Search, Liked songs, Now Playing; explicit `targetPackage`/`targetClass`,
  custom actions `app.sitara.music.action.SEARCH`, `.LIKED`, `.NOW_PLAYING`, icons from the existing vector set.
- `app/src/main/AndroidManifest.xml`: `<meta-data android:name="android.app.shortcuts" android:resource="@xml/shortcuts"/>`
  on `MainActivity`; strings for short and long labels.
- `app/src/main/kotlin/app/sitara/music/MainActivity.kt` and `AppViewModel.kt`: `shortcutTarget(intent)` pure mapping;
  Search asks the shell for the Search tab, Liked opens `DetailRoute.LikedSongs`, Now Playing opens the player. No
  duplicate navigation when the activity is already alive.
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`: add a monochrome layer only if the existing foreground vector is
  suitable; do not change the coloured icon.

**Tests:**
- `app` `LauncherShortcutsTest` (Robolectric): each action maps to its target, an unknown action maps to null, a normal
  launcher intent maps to null; package manager exposes three static shortcuts; every shortcut id is unique.
- `app` `ShortcutNavigationTest`: existing activity receives the intent through `onNewIntent` without recreating.
- No screenshot changes.

**Done when:** long-pressing the icon shows three shortcuts, each lands on the right screen with the app already open
or cold, and TalkBack reads the long labels.

## 8. Sleep timer fade-out

**Why:** the current timer stops dead at the deadline, which is jarring in bed. A short fade is the difference between
"the app stopped" and "the album ended".

**Files:**
- `core/player/.../SleepTimer.kt`: add `onFade: (Float) -> Unit = {}` and a pure `fadeGain(remainingMs, fadeMs)`.
  Tick at 50 ms only during the final 8 s, keep the public `Counting` state at one update per second, and restore gain
  to 1 on start/extend/cancel. End-of-track fire still pauses immediately.
- `core/player/.../PlayerPort.kt`: `fun setSleepGain(gain: Float) {}` default no-op so existing fakes compile.
- `core/player/.../Media3PlayerPort.kt`: hold a `SleepGain` (one float), apply `player.volume = gain` when not
  crossfading.
- `core/player/.../Crossfader.kt`: accept the same `SleepGain` and multiply every `main.volume`/`tail.volume` write by
  it. One owner for the final gain, no second writer fighting the blend.
- `core/player/.../PlaybackEngine.kt` and `PlaybackService.kt`: pass the shared gain, reset it when the timer leaves
  `Counting`, and never let a cancelled timer leave the player silent.

**Tests:**
- `SleepTimerTest`: `fadeStartsAtEightSeconds`, `fadeIsMonotonic`, `fadeEndsAtZeroThenPauses`, `cancelRestoresGain`,
  `extendRestoresGain`, `tickStateStillOncePerSecond`, `endOfTrackDoesNotFade`.
- `CrossfaderTest`: a sleep gain of 0.5 halves both sides at every phase; `stop` restores 0.375 rather than 1.
- `PlaybackEngineTest`: sleep timer sets and restores the gain on the fake port.
- No screenshot changes.

**Done when:** the last 8 s of a timer ramp smoothly to silence, pause happens once, and cancelling at any point
returns to full volume.

## Order, evidence and handoff

1 → 2 → 3 → 4 → 5 → 6 → 7 → 8. Each item is one reviewed commit (tests and code together), with the trailer
`Pass: 3 (dsh DeepSeek V4.1 Flash)`. Run `./gradlew --no-daemon --max-workers=2 assembleDebug testDebugUnitTest` before
committing and `./gradlew --stop` after. Run `gitleaks git --no-banner --log-opts=-1 .` before every commit.

After each item: update the matching [PARITY.md](PARITY.md) row, the 1.0.0 section of `CHANGELOG.md`, and the README
"What's new" section. At the end, write a short pass-3 section in `docs/reports/REPORT_v100.md` with the tests added,
the intentional screenshot changes, and the things still only verifiable on a phone.

Out of scope for this pass: Hindi translation (the 1.0.0 scope only requires Bangla and RTL; a machine translation
would be worse than none), Cast/listen-together/Wear/Discord, account sync, and any change to the signed release or
version code.
