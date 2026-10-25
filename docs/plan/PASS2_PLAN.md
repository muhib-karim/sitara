# SITARA100 pass 2 plan

> Pass 2 of 3, Claude Code · Opus 5.5, branch `beta/pass2-review`. Approved by the maintainer on 2026-10-25.
> Executed task by task, tests first (red, green, commit), one step per commit. No local Gradle, emulator or build:
> every build, unit test, screenshot check and Device screens run happens on GitHub Actions after the maintainer pushes
> the branch and watches CI. This session commits locally only: no push, tag or change to `main`. No new runtime
> dependency. Commit trailer `Pass: 2 (Claude Code Opus 5.5)`; the author comes from the repository's git config.
> Two checkpoints stop the work for a push and CI feedback: after the H/M review fixes, and after the bot-check work.
> Findings from the parallel Codex (GPT-6 Astra) review of pass 1 are merged into section 1 as they arrive.

## Context

Pass 1 (2026-10-23, `060fdc9..7440774`, 39 commits) finished Phase C: c5 export, c6 KuGou, c7 automix, c9 Spotify,
c10 polish (QR, previews, palettes, predictive back, strings + Bangla, a11y gate, baseline profile, perf gates). It is
green in CI at `5f22deb`. This pass does four things, in priority order:

1. Review the pass-1 diff and fix the real defects it finds.
2. Give the "YouTube bot-checked every route" case its own honest state, a typed `ChallengeRequired` failure, and a
   `ChallengeProvider` port (PLAN_ASTRA 4.5) whose shipped default is a no-op.
3. Tighten `tools/perf-thresholds.json` from the three measured Device screens runs.
4. Record it in PROJECT_BRAIN.

Method: three read-only review sweeps (export/KuGou/Spotify, automix, c10 UI/i18n/a11y) over `git diff 060fdc9 7440774`.
Each finding below was re-read in the source before it was kept. Line numbers are at `7440774`. Severity: H high, M
medium, L low. One claim was dropped: "the SAF tree grant dies with the activity". A tree grant from the picker
lasts until the device restarts.

---

## 1. Pass-2 review: defects and fixes

Each fix starts with the named failing test. Tests marked † are Robolectric (`app/src/testDebug`); the others are JVM.

### 1a. Export (c5)

| # | Sev | Where | Defect → failure | Fix | Test first |
|---|---|---|---|---|---|
| E1 | **H** | `app/.../DownloadExports.kt:94-96`, `core/data/.../export/ExportNames.kt:9` | The " (n)" suffix is added to the title **before** `exportFileName` cuts the stem to 120 chars. Two downloads whose "Artist - Title" is ≥120 chars and equal ignoring case make every candidate identical, so `generateSequence(...).first {}` never returns. `DownloadExports` runs on `appScope` (`Dispatchers.Main.immediate`, `SitaraApplication.kt:93`) and the loop is outside any `withContext`, so the app hits an **ANR** and stays on "Working" | `exportFileName(artist, title, ext, suffix = "")` cuts the stem to `MAX_NAME - suffix.length`, then appends the suffix. Cap `n` at 999 and then use the track id as the suffix. Run `exporter.export` under `withContext(Dispatchers.Default)` | `ExportNamesTest.suffixSurvivesTheCut`; `DownloadExporterTest.twoLongNamesOfOneSongBothExport` (with a timeout) |
| E2 | M | `DownloadExports.kt:66-70, 88, 142-147`; `export/OggOpusWriter.kt:41-47`; `export/WebmReader.kt:80` | One bad song ends the whole export as `FOLDER_UNWRITABLE`. Triggers: an `IOException` from `readWhole` (download deleted mid-export, so a span is missing), an `IllegalArgumentException` from `isOpusWebm` (called outside the try), or an `IllegalStateException` from the provider. The user is told to pick another folder and the rest is never written | Catch per song (`IOException`, `IllegalArgumentException`, `IllegalStateException`, keep `OutOfMemoryError`) and count it as **can't export**. Folder errors stay fatal: `ExportFolder` wraps its own failures in `ExportFolderException`, and only that maps to `FOLDER_UNWRITABLE`. Move `isOpusWebm` inside the guarded block. Add a `cantExport` count to `DownloadExport.Done`, with a `ds_export_cant` plural in en and bn (this also fixes "skipped, not fully downloaded" being used for UNKNOWN containers and >160 MB songs) | `DownloadExporterTest.unreadableSongIsCountedOthersExport`, `.corruptWebmHeaderIsCopiedUntagged`, `.folderFailureIsStillFatal` |
| E3 | M | `DownloadExports.kt:169-178` (`DocumentTreeFolder.write`) | A write that fails midway (drive full, OOM in a tagger, process killed) leaves a truncated `.opus`/`.m4a` under its final name. It looks complete, which is review focus 1 of SITARA100 | `ExportFolder.delete(name)`. The exporter deletes a file it created when `write` throws, and `DocumentTreeFolder` uses `DocumentsContract.deleteDocument`. A file that existed before is replaced only by a write that completes: write to `name.part`, then `renameDocument` | `DownloadExporterTest.failedWriteLeavesNoFile`, `.failedRewriteKeepsOldFile` |
| E4 | M | `ExportNames.kt:38` | `"[length:%02d:%02d]".format(...)` uses the default locale, so with the app in বাংলা the header is `[length:০৩:৪৫]` and LRC readers ignore it | `String.format(Locale.ROOT, ...)` | `ExportFormatsTest.lrcLengthUsesAsciiDigitsInBangla` (default locale `bn`) |
| E5 | L | `export/Mp4Tagger.kt:17-19, 78-80` | `delta` is measured on a pass that copies `moov` children verbatim. The shifting pass rebuilds nested containers with 8-byte headers, so a nested 64-bit-size header or trailing bytes change the size and every `stco`/`co64` is off by N. The audio is silently corrupt but counted as "tagged" | After the second pass, `if (shifted.size != newMoov.size) throw UnsupportedAudioException(...)`, so the song is copied untagged | `ExportFormatsTest.nestedLargeSizeBoxIsNotMisShifted` |
| E6 | L | `DownloadExports.kt:94-113`; `SongDownloads.downloaded()` (newest first) | Names are assigned newest-first, so a new download of the same name takes the old file's name. The old `.lrc` is never removed and ends up beside a different song | Assign names oldest-first. When a song has no synced lyrics, delete an existing `<stem>.lrc` | `DownloadExporterTest.namesStayStableAcrossExports`, `.staleLrcRemoved` |
| E7 | L | `ExportNames.kt:9, 15-19` | The cap is 120 UTF-16 chars, so a Bangla/CJK name can reach ~360 bytes. The provider then rewrites it, `known` misses it, and every re-export makes `… (1).opus`. A cut can also split a surrogate pair, and 0x7F is not stripped | Cap the stem at 200 UTF-8 bytes without splitting a code point, and strip 0x7F. Key `known` by the `COLUMN_DISPLAY_NAME` the created document got | `ExportNamesTest.longBanglaNameFitsIn255Bytes`, `.surrogatePairNotSplit` |

### 1b. Lyrics and import (c6, c9)

| # | Sev | Where | Defect → failure | Fix | Test first |
|---|---|---|---|---|---|
| K1 | L | `source/lyrics/.../KugouLyricsProvider.kt:88-94, 45` | When `withoutCredits` leaves only `[id:]`/`[ar:]` tags, the result is stored as `plain`. A non-null `plain` is never looked up again, the screen shows nothing, and the exporter writes the tag junk into LYRICS/©lyr | If no timestamped line and no non-tag text line survives, return `CachedLyrics(null, null, now)` (a miss, retried after a week) | `KugouLyricsProviderTest.creditsOnlyAnswerIsAMiss` |
| S1 | L | `core/data/.../imports/PlaylistImporter.kt:163` | An English `"Spotify playlist"` fallback becomes the playlist's name, and it says "playlist" for albums too | Pass the localised fallback in, as `readPlaylistFile(..., fallbackName)` does (`app_imported_playlist`) | `PlaylistImporterTest.spotifyNamelessListGetsGivenFallback` |

### 1c. Automix (c7)

| # | Sev | Where | Defect → failure | Fix | Test first |
|---|---|---|---|---|---|
| A1 | M | `core/player/.../automix/MediaCodecRegionDecoder.kt:38-50, 78, 142-145`; `SongAnalyser.kt:70-82` | `decodeSide` is a blocking loop that never checks for cancellation. `follow()` cancels jobs for songs skipped past, but their decodes keep reading streams under `oneAtATime`. `MAX_STEPS = 200_000` counts loop turns at up to 20 ms each, so a codec that stops answering holds the lock (and the service `Context`) for ~66 min | `decodeSide(..., keepGoing: () -> Boolean)`, called with `{ job.isActive }` from `withContext`. Replace `MAX_STEPS` with a wall-clock deadline (`DECODE_BUDGET_MS = 20_000`, from `SystemClock.elapsedRealtime`) | `SongAnalyserTest.skippedSongReleasesTheLockAtOnce` (fake decoder that blocks until cancelled); `DecodeBudgetTest` for the pure deadline helper |
| A2 | M | `Crossfader.kt:152-153` | Once beat analysis is in, the plan's fade point moves earlier (often 10-20 s). A seek into that gap, or an intro analysed late, makes `positionMs >= plan.fadeAtMs` on every check, so the song gets **no fade at all**, even though a plain fade at `duration - window` was still possible | When `plan.onBeat` and the position is past `plan.fadeAtMs`, re-run the check with the plain plan | `CrossfaderTest.seekPastBeatFadeFallsBackToPlainFade` |
| A3 | M | `Crossfader.kt:194, 223-227` | `next` is captured before the ≤1 s tail start and 80 ms hand-over. A "Play next" or removal in that window seeks to a different item with the old song's `incomingStartMs`. `stop()` then runs while the coroutine continues, `onBlend(plan)` fires after `onBlend(null)`, and the readout "Automix · 120 → 124 BPM" stays on screen | Before seeking, re-read `nextMediaItemIndex` and require `!= INDEX_UNSET` and the item `== next`. Otherwise set `fading = null`, call `stop()` and return. Keep a `blendShown` flag that `stop()` always clears | `CrossfaderTest.queueEditDuringHandOverStopsCleanly`, `.readoutClearedAfterAbortedHandOver` |
| A4 | L | `Crossfader.kt:225-230` | The tail's speed is set only when `tailSpeed != 1f`, but `endBy` assumes `session.speed`. A tuning change in the ~10 s after arming (1× to 2×) cuts the blend off halfway | Always set `tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch)` | `CrossfaderTest.speedChangeAfterArmingKeepsWholeBlend` |
| A5 | L | `MediaCodecRegionDecoder.kt:37, 44` | Analysis hands the resolved URL straight to `MediaExtractor.setDataSource(String)`, skipping the https-only `StreamPolicy.mayStream` that playback enforces (`StreamUriResolver.kt:43`) | Return null unless `StreamPolicy.mayStream(url)` | `StreamPolicyTest`-level case through a small `analysisUrl()` helper |
| A6 | L | `PlaybackService.kt:187` | The analyser follows `queue.upNext.firstOrNull()`, but the crossfader follows the player's next item. With repeat-all the wrap-around song is never analysed; with repeat-one the next song is streamed for nothing | Use `queue.followingEntry?.track` (already in `QueueState`) | `QueueEngineTest.followingEntryWrapsWithRepeatAll` (if not already pinned) + `PlaybackServiceTest.analyserFollowsTheWrapAround` |
| A7 | L | `SongAnalyser.kt:80, 95-97` | An old job's `finally { jobs.remove(key) }` can remove a newer job for the same key (follow A,B → A,C → A,B), so the newer job can't be cancelled | Launch `LAZY`, store it, then start it; in `finally` call `jobs.remove(key, job)` | `SongAnalyserTest.reAskedSongStaysCancellable` |
| A8 | L | `AutomixPlanner.kt:61`; `BeatTracker.kt:114-133` | `listOf(16,8,4,2,1).first { … }` throws `NoSuchElementException` when a bar is over 8 s (<30 BPM, reachable from a bad stored row). It runs in the crossfader's loop on the service scope, which has no handler, so the **process crashes**. The tracker reads `ac[best + 1]` out of bounds when `maxLag < minLag` (input under ~0.6 s) | `firstOrNull { … } ?: return fallback`; `if (maxLag <= minLag) return minLag.toDouble() to 0.0` | `AutomixPlannerTest.barLongerThanEightSecondsFallsBack`, `BeatTrackerTest.veryShortInputHasNoTempo` |
| A9 | L | `feature/player/src/main/res/values{,-bn}/strings.xml:30-31`; `PlaybackService.kt:147` | `%3$d bars` is not a plural, so a 1-bar blend reads "1 bars". The BPMs shown ignore session speed and the tail's stretch ("tempos as heard" says otherwise) | `<plurals name="player_automix_bars">` composed into the readout and description; show `bpm × session.speed` (× `tailSpeed` for the outgoing song) | `TranslationsTest` covers the plurals; `PlayerInteractionTest.automixReadoutSaysOneBar`† |
| A10 | L | `MediaCodecRegionDecoder.kt:61-63` | With no `KEY_DURATION` and `durationMs == 0`, the OUTRO decodes from 0, so the song's start is stored as its end | Return null for OUTRO when `durationUs <= 0` | Covered by the `DecodeBudgetTest` helper (the region maths is moved into a pure `regionOf(side, durationUs)`) |
| A11 | L | `PlaybackService.kt:139-140`; `SongAnalyser.kt:87-89` | An analysis deferred on mobile data is only asked again when the queue changes, so joining Wi-Fi never helps the song playing now | `ConnectivityManager.registerDefaultNetworkCallback`: on `NET_CAPABILITY_NOT_METERED`, re-call `analyser.follow(current, next)`; unregister in `onDestroy` | `SongAnalyserTest.deferredSideIsAskedAgainOnRefollow` (the callback itself is a thin Android shim) |

Not counted as a defect, to decide in pass 3: `matchDb` uses unlevelled loudness, so with levelling on, automix may
lower the louder side twice (up to 6 dB). That gets an ear check on a phone before any change.

### 1d. c10: share, settings, i18n, a11y

| # | Sev | Where | Defect → failure | Fix | Test first |
|---|---|---|---|---|---|
| U1 | **M-H** | `app/.../SitaraShell.kt:530-539` with `designsystem/Sheet.kt:17-19` | "Share QR image": `close { scope.launch { shareQrCard(...) } }`. `scope` belongs to the `shareTarget?.let` block. `close` hides the sheet, then `onDismiss` sets `shareTarget = null`, which leaves composition and cancels `scope` while the 1080×1280 PNG is being written on IO. The chooser never opens and **the tap silently does nothing** | Share first, close after: `onShareImage = { scope.launch { shareQrCard(context, target); shareTarget = null } }` with `scope` hoisted above the `let` (as `StatsShare`/`LyricShare` already do) | `ShareInteractionTest.shareImageOpensTheChooser`† (next started activity is `ACTION_CHOOSER` with an image stream) |
| U2 | M (likely) | `feature/settings/.../SettingsScreen.kt:248-259` | `picking` is `rememberSaveable`, and `close {}` sets `applicationLocales` before the hide finishes. The activity recreates with `picking = true` saved, so the language sheet reopens in the new language | Set `picking = false` first, then set `applicationLocales` directly (not through `close`) | `LanguageSettingTest.pickingALanguageDoesNotReopenTheSheet`† (`@Config(sdk = 33)`, scenario recreate) |
| U3 | M | `app/src/testDebug/.../AccessibilityGateTest.kt:99` | `clipped = bounds.left <= 0f \|\| bounds.top <= 0f` exempts every full-width row (track rows, `LinkRow`, `SwitchRow`, `Choice`) from the 48 dp check. A 36 dp row passes, so **the gate cannot fail for the controls that matter most** | Count a control as clipped only if it actually runs past the root: `left < 0 \|\| top < 0 \|\| right > rootW \|\| bottom > rootH`. Then fix whatever the stricter gate reports (budgeted as its own commits; each fix is a `Modifier.heightIn(min = 48.dp)` at the row component) | The gate itself goes red first; then green per fix |
| U4 | M-L | `core/model/.../ShareLinks.kt:16`; `core/common/.../Outcome.kt:29-37` (`formatListening`); `core/model/.../LocalSongs.kt:56, 68, 70` | English shown in Bangla: "Artist" on the artist share sheet **and drawn into the QR card PNG**; "h"/"min" on Stats and the stats card (with Latin digits next to Bengali ones); "Various artists", "Phone storage", "1 song/N songs" on On this phone | Callers pass labels in: `Artist.shareTarget(subtitle)` with `ds_artist`; `library_listened_h`, `library_listened_min` and `library_listened_h_min` plurals in feature/library used by Stats and StatsShare; `LocalSongs.groups(labels)` plus `pluralStringResource` in `LocalScreen` | U5 first, then `TranslationsTest` green |
| U5 | M-L | `app/src/test/.../TranslationsTest.kt:61-62` | The literal check only matches `Text("…` and skips `core/model` and `core/common`, which is how U4 passed. It misses `contentDescription = "…"`, `Icon(x, "…")`, `CustomAccessibilityAction("…")`, `Text(text = "…")` | Widen to string literals in those positions plus user-facing literals in `core/model`/`core/common` model labels, with an explicit allow-list (brand names, "English", "বাংলা", LRC header keys, URLs) | It goes red on U4's sites, then green after U4 |
| U6 | L | `core/designsystem/.../CollectionComponents.kt:67, 71` | Album/playlist/artist tiles open the preview on long-press, but TalkBack announces "More options" | `ArtworkTile(onLongClickLabel = …)`; preview callers pass `ds_preview` | `PreviewInteractionTest.tileLongPressIsLabelledPreview`† |
| U7 | L | `core/player/.../PlaybackService.kt:180-183`; `SitaraApplication.kt:184` | After a language change, the notification/lock-screen buttons keep their old labels until like, shuffle or repeat changes, and the widget keeps its old text | `PlaybackService.onConfigurationChanged` re-posts `SessionActions.buttons(...)`; the Application's `ComponentCallbacks` call `SitaraWidget().updateAll(this)` on a locale change | `PlaybackServiceTest.localeChangeRepostsButtons` |

### 1e. From the Astra review (`docs/review/PASS2_ASTRA_REVIEW.md`)

Codex (GPT-6 Astra) reviewed pass 1 in parallel. Its #1, #2, #3, #7, #8, #12, #16, #18 and #19 are E1, E7, E2, A1, A7,
U1, U3, U4 and E2 above. The new items below were each re-read in the source and hold; Source: Astra.

| # | Sev | Where | Defect → failure | Fix | Test first |
|---|---|---|---|---|---|
| X4 | M | `DownloadExports.kt:88, 110` | A WebM marked `A_OPUS` whose `OpusHead` is missing passes `isOpusWebm`, the remux fails, and the fallback writes the raw WebM into the `.opus` name already picked, so apps expecting Ogg Opus can't read it | The untagged fallback of an Opus remux writes `<stem>.webm`, deletes any partial `.opus`, and the `.lrc` follows the name actually written | `DownloadExporterTest.failedOpusRemuxIsCopiedAsWebm` |
| X5 | M | `DownloadExports.kt:118` (`lyricsOf`) | Synced and plain text are picked independently across providers, so choosing YouTube Music's plain lyrics over a wrong LRCLIB synced match still exports LRCLIB's `.lrc` | Take the chosen provider's row as a unit; fall back to the other providers only when that row has no lyrics | `DownloadExporterTest.chosenPlainLyricsKeepARejectedLrcOut` |
| X6 | M | `automix/SongAnalyser.kt:52, 66`; `PlaybackService.kt:189` | `follow()` returns early when disabled, before cancelling, so turning Automix off leaves queued and running analyses resolving, reading and decoding | `enabled = false` cancels and clears every job and its `asked` mark, so turning it on again retries unfinished sides | `SongAnalyserTest.turningAutomixOffCancelsItsAnalyses` |
| X9 | M | `SongAnalyser.kt:54, 79` | `known` keeps 64 songs but `asked` keeps every success, so a song evicted from `known` is never read back from Room until the service restarts | `asked` holds only running and failed sides; a side done before is looked up in the store again (no decode) | `SongAnalyserTest.evictedAnalysisIsReadBackFromTheStore` |
| X10 | M | `Crossfader.kt:110` | Seeks within the incoming song are exempt for the whole blend (`newPosition.mediaItem != handedTo`), so a listener's seek in song b leaves the outgoing audio and the attenuation running | Exempt only the one hand-over seek, once | `CrossfaderTest.aSeekWithinTheIncomingSongEndsTheBlend` |
| X11 | M | `Crossfader.kt:215, 240`; `AutomixPlanner.kt` | Exactly equal tempos give `tailSpeed == 1f`, which turns beat correction off, so the offset from the tail's start and the 80 ms hand-over stays for the whole blend | `Transition.tempoMatched`; nudge onto the beat whenever tempos are matched, also at 1:1; unmatched tempos stay unnudged | `CrossfaderTest.equalTemposAreNudgedOntoTheBeat`, `AutomixPlannerTest.equalTemposCountAsMatched` |
| X13 | M | `feature/library/.../CollectionPreviewSheet.kt:59, 96` | The header, the wrapping buttons and five song rows sit in a plain `Column`; at 200 % text or in a short window the last rows are clipped with no way to reach them | `verticalScroll` on the sheet's column | `PreviewInteractionTest.fifthSongIsReachableAtLargeTextInAShortWindow`† |
| X14 | M | `source/lyrics/.../KugouLyricsProvider.kt:143` | The artist check accepts substrings, so "Low" matches "Slowdive" and a same-title song within 3 s gives another artist's lyrics | Compare whole normalised names after splitting collaborations (notes in brackets dropped) | `KugouLyricsProviderTest.anotherArtistContainingTheNameIsRefused` |
| X15 | M | `KugouLyricsProvider.kt:154` (`normalised`) | `isLetterOrDigit` drops combining marks, so Bangla `তারা` and `তীর` both become `তর` and a wrong song's lyrics can be cached | NFC, then keep letters, digits and combining marks (`Mn`/`Mc`) | `KugouLyricsProviderTest.banglaVowelSignsKeepTitlesApart` |
| X17 | M | `tools/perf_gate.py:45, 58` | A start with no `TotalTime` is dropped, so one good start out of five passes as "the median of five" | `check` fails unless all five starts were measured; folded into the perf commit (section 3) | `test_perf_gate.py.test_missing_cold_starts_fail_the_gate` |

Checked and sound, so no work is needed: the QR encoder (RS, interleaving, version/format bits, masks, v10 count
bits), Ogg CRC/granules/pages, WebM lacing, MP4 64-bit/co64/tfhd/tfra parsing, `readWholeDownload`, cancellation
re-throws, MediaCodec/MediaExtractor release and format-change handling, Room 9→10→11 auto-migrations, predictive
back, `localeConfig`, en/bn key and argument parity across all modules (scripted), plural `other` forms.

### Notes from doing the work

- U3: Compose already pads a pointer control's touch target to 48 dp, so the old exemption mostly hid semantics-only
  controls. The gate now measures every control whole (its own size, or its touch target where that is larger). The
  rows read for it are 48 dp or taller, so no row changes were made; CI says whether any control fails.
- E3: a failed write deletes the file it was writing, including an earlier export's file of that name, rather than
  writing to a `.part` file and renaming it. Not every documents provider supports rename, so this works on all of them.
- E2: songs over the 160 MB cap still count as "not fully downloaded" (a rare case; `readWholeDownload` returns null).
- A1: the fix is in `decodeSide`, which needs `MediaCodec`, so it is tested through `DecodeBudget`. A fake-decoder test
  in `SongAnalyserTest` wouldn't exercise it, so there isn't one.
- CI 40189822852 on checkpoint 1: the stricter gate flagged the track row's More button (40 dp). The row now gives it
  48 dp. The gate's own fixture still passed because Compose pads every on-screen touch bound to 48 dp and empties
  off-screen ones, so the gate now measures layout size (the node's own, or its layout node's, which counts
  Material's minimum interactive wrapper) and not touch bounds. The QR image test failed on FileProvider's static root
  cache, which carries one Robolectric test's data folder into the next. Sharing tests now reset it; the app's paths
  file was already right.
- CI 40190651496 on f7eb580: the layout measure failed 12 screens with widths of 40 dp of padding plus one pixel per
  character ("Sign in with Last.fm" 46.7 dp): Robolectric's legacy graphics, not a wrong node. The gate now runs with
  native graphics (as the screenshots do). Plain lyric lines are really 44 dp tall at a 44 dp pitch and keep their
  spacing under one named exemption (`PLAIN_LYRIC_LINE`: at least 48 dp wide and 24 dp tall, WCAG 2.5.8). Two new
  fixtures check that a bare 40 dp control fails and Material's icon button passes. ktlint: one import order slip.
- X11 turned out small: `Transition.tempoMatched` plus one condition, with planner and crossfader tests. It is fixed
  rather than listed as next.
- A6 is tested through `QueueState.followingEntry` (the service change is one line). U7's widget redraw runs on any
  configuration change (language, dark theme) and has no Glance test.
- E7: `known` is still keyed by the name Sitara asked for. The 200-byte cap removes the reason providers rename.
- The perf commit (section 3) went in before checkpoint 2, so one push checks the new limits too.

---

## 2. Bot check: an honest state, a typed failure, and a token port

### What the user sees today

Every route's failure goes into one `StreamUnavailableException` (`source/api/.../MusicSource.kt:141`). That is wrapped
in a plain `IOException` (`core/player/.../StreamUriResolver.kt:41`). `PlaybackService.EngineListener.onPlayerError`
drops the exception (`PlaybackService.kt:304`) and the engine keeps only `failedUid` (`PlaybackEngine.kt:254`). Result:
the same "Couldn't play this song" with Try again and Skip as for any failure, and the system surfaces say "Couldn't
play this song. Try again, skip it, or play a download." Nothing says the network is the problem, and Skip just
fails again.

The same path also has a found defect (it predates pass 1). `PlaybackService` sets no `LoadErrorHandlingPolicy`, so
Media3's default retries a failed load 3 more times (after 0, 1 and 2 s), and the failed prefetch
(`PrefetchingStreamResolver.kt:46`) is looked up again. On a bot-checked network one song costs up to **15 passes over
the three routes**. That is the "storm of anonymous client identities" PLAN_ASTRA 4.3 forbids, and the error appears
seconds late.

Facts checked against NewPipeExtractor v0.26.5 upstream source:
- `YoutubeStreamExtractor` throws `SignInConfirmNotBotException` when the status is `LOGIN_REQUIRED` and the reason
  contains "a bot". Song-specific refusals have their own types: `AgeRestrictedContentException`,
  `PrivateContentException`, `GeographicRestrictionException`, `YoutubeMusicPremiumContentException`,
  `PaidContentException`, `AccountTerminatedException`.
- `OkHttpDownloader` already turns HTTP 429 into `ReCaptchaException`.
- `ClientStreamResolver` reads the raw `playabilityStatus` for visionOS and iOS.
- `NewPipe.init(downloader)` keeps the default en-GB localisation, so reasons arrive in English.
- `YoutubeStreamExtractor.setPoTokenProvider(PoTokenProvider?)` is static. `PoTokenProvider` has `getWebClientPoToken`,
  `getWebEmbedClientPoToken`, `getAndroidClientPoToken` and `getIosClientPoToken`, and must return null for "none".
- `YoutubeStreamHelper.getIosPlayerResponse(..., PoTokenResult?)` puts `playerRequestPoToken` in
  `serviceIntegrityDimensions.poToken`. Stream URLs then need `&pot=<streamingDataPoToken>`. Sitara passes `null`
  today (`ClientStreamResolver.kt:34`).

### Design

**Typed failure (`:source:api`, `MusicSource.kt` or a new `StreamFailures.kt`).** The resolver stays exception-based;
a full `SourceResult` migration is not in this pass.
```kotlin
enum class Refusal { CHALLENGE, SONG, OTHER }      // what one route could tell
class StreamRefusedException(val routeId: String, val refusal: Refusal, message: String, cause: Throwable? = null) : IOException(message, cause)

sealed interface StreamFailure {
    data object ChallengeRequired : StreamFailure   // YouTube asked this network to prove it isn't a bot
    data object Other : StreamFailure
}
fun failureOf(causes: List<Throwable>): StreamFailure   // pure
```
`StreamUnavailableException.failure` = `failureOf(causes)`. The rule is **ChallengeRequired** when at least one route
refused with `CHALLENGE` and none refused with `SONG`. A song-specific refusal (private, age, region, Premium, paid,
removed channel) means the song is the problem, not the network, and stays `Other`. Offline/timeout causes are
`OTHER` and don't veto, since a challenged route proves the network reached YouTube. Cancellation still propagates
untouched.

**Route classification (`:source:youtube`, new `RouteRefusals.kt`).**
- `refusalOf(routeId, e)`: `SignInConfirmNotBotException` or `ReCaptchaException` (429 "unusual traffic") →
  `CHALLENGE`; the six song-specific types above → `SONG`; everything else → `OTHER`. It never wraps
  `CancellationException`/`InterruptedIOException`.
- `refusalOf(routeId, status, reason)` for raw player responses mirrors NewPipe's own check: `LOGIN_REQUIRED` + reason
  containing "a bot" (ignore case) → `CHALLENGE`; `LOGIN_REQUIRED` + private/inappropriate, or `UNPLAYABLE`/`ERROR`
  with country/Premium/payment/members/terminated → `SONG`; else `OTHER`.
- `YouTubeStreamResolver.kt:20` and `ClientStreamResolver.kt:49-51` throw `StreamRefusedException` instead of bare
  `IOException`. Messages keep the status and reason for logcat, with no URLs or tokens.

**Challenge port (`:source:youtube`, new `ChallengeProvider.kt`)**, per PLAN_ASTRA 4.5:
```kotlin
/** Proof-of-origin tokens for one client's player request for one video; null when there is none (the default). */
fun interface ChallengeProvider { fun tokenFor(client: ChallengeClient, videoId: String): ChallengeToken? }
enum class ChallengeClient { ANDROID, IOS }
class ChallengeToken(val visitorData: String, val playerRequestToken: String, val streamingDataToken: String, val expiresAtMs: Long) {
    override fun toString() = "ChallengeToken(redacted)"            // never in logs or diagnostics
}
object NoChallengeProvider : ChallengeProvider { override fun tokenFor(client: ChallengeClient, videoId: String) = null }
internal class NewPipePoTokens(provider, now: () -> Long) : PoTokenProvider  // web/webEmbed → null; ANDROID/IOS → provider, expired → null
```
- `installNewPipe(challenges: ChallengeProvider = NoChallengeProvider)` (`NewPipeSetup.kt`) calls
  `YoutubeStreamExtractor.setPoTokenProvider(...)` **only** for a real provider. With the default it stays `null`, so
  NewPipe's Android path (reel endpoint when no provider) is byte-for-byte today's.
- `youTubeStreamRoutes(quality, challenges)`: the iOS route passes `challenges.tokenFor(IOS, id)?.toPoTokenResult()`
  and appends `pot=<streamingDataToken>` to the chosen format URL when a token was used. visionOS takes no token.
- Boundaries, written into the file's KDoc and ARCHITECTURE: the only implementation shipped is `NoChallengeProvider`.
  No token farm, no third-party token service or installer, no WebView/BotGuard run, no remote script `eval`, no
  hard-coded token, tokens only in memory and scoped to video + visitor + client with an expiry. A future provider
  needs a sandboxed audited engine per PLAN_ASTRA 4.5 and its own review.

**No retry storm (`:core:player`, new `StreamLoadErrorPolicy.kt`).** It extends `DefaultLoadErrorHandlingPolicy`.
`getRetryDelayMsFor` returns `C.TIME_UNSET` when the cause chain holds a `StreamUnavailableException`, since every
route was already asked once. Other errors (a CDN hiccup mid-song) keep the default retries. It is set on the
`DefaultMediaSourceFactory` in `PlaybackService.kt:111`. One tap of Try again is then one pass over the routes, and
the error shows at once.

**Engine and session (`:core:model`, `:core:player`).**
- `enum class PlaybackFailure { SONG, CHALLENGE }` in `core/model/.../Playback.kt`.
- `core/player/.../PlaybackFailures.kt`: `failureOf(error: Throwable): PlaybackFailure` walks the cause chain (cycle
  guarded) for `StreamUnavailableException.failure == ChallengeRequired`.
- `PlaybackSnapshot.failedUid` becomes `failed: FailedEntry(uid, kind)?`. `failed: Boolean` stays, and
  `failure: PlaybackFailure?` is added. `PlaybackEngine.onPlayerError(kind = SONG)`; `retry()` and "never skips on its
  own" are unchanged.
- `PlaybackService.EngineListener.onPlayerError(error)` calls `engine.onPlayerError(failureOf(error))`.
- `WordedErrors(player) { error -> … }` gets the exception, so the session words a challenge as
  `player_service_bot_check` for the notification, lock screen and Android Auto.

**Your own copy (`:core:data`, new `imports/OwnCopy.kt`).** `ownCopy(of: Track, candidates: List<Track>): Track?`:
- Candidates are songs on the phone and downloads, other than the failed id.
- It reuses `matchScore(SourceSong(of.title, of.artist, of.durationMs), c)` from `MatchScore.kt` and needs `CONFIDENT`
  (0.8).
- Highest score wins; on a tie, a phone song beats a download.

A downloaded copy of the **same** id never reaches the resolver, because `CacheDataSource` serves it first. So this
covers the other uploads of the same song, such as the album version or the Topic channel, and your own files.

**UI (`:feature:player`, `:app`).**
- `PlayerUiState.failed: Boolean` becomes `failure: PlaybackFailure?` (with `val failed get() = failure != null`), plus
  `ownCopy: Track?`. New action `PlayerActions.playOwnCopy()`; `AppViewModel` calls `engine.playNext(listOf(copy))`
  then `engine.next()`. `AppViewModel` computes `ownCopy` only while `failure == CHALLENGE`, from `songDownloads.songs`
  and `LocalIndex.songs`.
- Now Playing (`PlayerControls.kt:113` `PlaybackFailed`): for `CHALLENGE`, a title (max 2 lines), a body (max 3 lines)
  and buttons **Try again** (primary) and **Play your copy** (only when `ownCopy != null`). Skip stays on the
  transport's Next. The polite live region is kept. The p3 rule holds: the scrubber and transport stay put and the
  cover gives up the room.
- The mini player (`PlayerSheet.kt:255-275`) shows the short line, with Try again and Next as today.
- Copy (en). `values-bn` is drafted at implementation and listed for the native editor:
  - `player_bot_check_title`: "YouTube is asking this network to prove it isn't a bot"
  - `player_bot_check_body`: "Sitara can't answer that check. It may pass later or on another network. Downloads and songs on this phone still play."
  - `player_play_own_copy`: "Play your copy"
  - `player_bot_check_short`: "YouTube bot check on this network"
  - `player_service_bot_check` (core/player): "YouTube is asking this network to prove it isn't a bot. Downloads and songs on this phone still play."
  - The copy never says "sign in" (Sitara has no sign-in) and never promises a bypass.

### Files

- `source/api/src/main/kotlin/app/sitara/music/source/api/MusicSource.kt` (+ `StreamFailures.kt`)
- `source/youtube/src/main/kotlin/app/sitara/music/source/youtube/{RouteRefusals,ChallengeProvider}.kt` (new),
  `ClientStreamResolver.kt`, `YouTubeStreamResolver.kt`, `NewPipeSetup.kt`, `AudioStreamSelection.kt` (pot param)
- `core/model/src/main/kotlin/app/sitara/music/core/model/Playback.kt`
- `core/player/src/main/kotlin/app/sitara/music/core/player/{PlaybackFailures,StreamLoadErrorPolicy}.kt` (new),
  `PlaybackEngine.kt`, `PlaybackService.kt`, `WordedErrors.kt`, `res/values{,-bn}/strings.xml`
- `core/data/src/main/kotlin/app/sitara/music/core/data/imports/OwnCopy.kt` (new)
- `feature/player/src/main/kotlin/app/sitara/music/feature/player/{PlayerUiState,PlayerControls,PlayerSheet}.kt`,
  `res/values{,-bn}/strings.xml`
- `app/src/main/kotlin/app/sitara/music/{AppViewModel,SitaraApplication}.kt` (pass `NoChallengeProvider` explicitly)
- `docs/ARCHITECTURE.md` (Stream source fallback: the failure kinds, the no-retry policy, the port and its boundaries)

### Tests

- `source/api` `FallbackStreamResolverTest`: `allRoutesChallengedIsChallengeRequired`,
  `challengePlusOfflineIsChallengeRequired`, `challengePlusSongRefusalIsOther`, `noChallengeIsOther`,
  `cancellationStillPropagates`.
- `source/youtube` `RouteRefusalsTest`: each NewPipe exception maps to its kind; playability `LOGIN_REQUIRED` + "Sign in
  to confirm you’re not a bot" (curly apostrophe) → CHALLENGE; age/private/country/Premium → SONG; `UNPLAYABLE` with no
  reason → OTHER.
- `source/youtube` `ClientStreamResolverTest`: `botCheckedResponseIsChallengeRefusal`, `iosRouteSendsTokenAndAddsPot`,
  `withoutProviderRequestIsUnchanged`.
- `source/youtube` `ChallengeProviderTest`: `noOpProviderGivesNothing`, `expiredTokenIsDropped`,
  `webClientsNeverGetATokenFromThePort`, `tokenNeverPrinted`, `installKeepsNewPipeProviderNullByDefault`.
- `core/player`:
  - `PlaybackFailuresTest`: a challenge through `ExoPlaybackException → IOException → StreamUnavailableException` →
    CHALLENGE; others → SONG; cycles are safe.
  - `StreamLoadErrorPolicyTest`: no retry for an unavailable stream; the default for an `HttpDataSourceException`.
  - `PlaybackEngineTest`: `challengeIsKeptUntilRetry`, `retryClearsChallenge`, `challengeNeverSkips`.
  - `WordedErrorsTest` (new): the challenge and generic wording, each worded once per failure.
- `core/data` `OwnCopyTest`: confident match found; same id ignored; a weak match ignored; a phone song beats a download
  on a tie; Bangla titles.
- `app` † `PlayerInteractionTest`: `botCheckSaysSoAndOffersTryAgain`, `botCheckWithCopyPlaysIt` (the engine gets
  playNext + next), `botCheckWithoutCopyHasNoCopyButton`, `botCheckKeepsTransportOnASmallPhone` (`w360dp-h640dp`).
  `AccessibilityGateTest` adds the bot-check Now Playing state.
- `app` † `ScreenshotTest`: `player_bot_check` (dark), `player_bot_check_copy` (light), `player_bot_check_small`
  (360×640), `mini_player_bot_check`, `player_bot_check_bn`. The existing `failed = true` cases move to
  `failure = PlaybackFailure.SONG` with no pixel change. Baselines come from a Record screenshots run after the maintainer
  pushes, and are inspected before commit.

---

## 3. `tools/perf-thresholds.json`

Measured medians at `2a98ef4`/`5f22deb`/`7440774`: cold start **1549/1323/1444 ms** (mean 1439, a 17 % spread between
runs; single starts 1284-1503, and 1413-1733 in the first run). Frame p90 was **150 ms** in both measured runs.

```json
{
  "comment": "Device screens (API 34 emulator, software rendering, shared GitHub runner) fails when a value passes these. Cold start is the median of five `am start -W` on the minified build compiled with its profile: medians 1549, 1323 and 1444 ms at 2a98ef4, 5f22deb and 7440774 (single starts 1284-1733). 2000 ms is 1.3x the worst median and 1.4x their mean, above the 17 % run-to-run spread, so noise passes and a regression of about 450 ms (a blocking read or eager init on the main thread) fails. Frame p90 is one gfxinfo histogram reading while Home scrolls; it was 150 ms in both measured runs. Above 100 ms gfxinfo reports in 50 ms buckets (150, 200, 250 …), so 200 lets one bucket of noise through and fails at two. Re-measure and lower again after five more green runs; never raise a limit to pass a run without a recorded cause. See docs/plan/PASS2_PLAN.md.",
  "cold_start_ms": 2000,
  "frame_p90_ms": 200
}
```

Plus `tools/test_perf_gate.py`: `test_thresholds_file_stays_tight` reads the real file and asserts
`cold_start_ms <= 2000` and `frame_p90_ms <= 200`, so a later loosening shows up in review as a test change. Python
tests are not Gradle, so they run locally (`python3 -m unittest` from `tools/`) and in CI.

Caveat in the report: Home's scroll content comes from the live feed on CI's network, so frame p90 can move with what
loads. If it flakes at 200, switch the swipe target to Library (local fixtures) before loosening anything.

---

## 4. PROJECT_BRAIN update (applied at the end of the pass, adjusted to the real CI run numbers)

**Status**, a new line after the v1.0.0 candidate:
> - SITARA100 pass 2 (Claude Code / Opus 5.5) on `beta/pass2-review`, not merged, no tag: review of pass 1 fixed an
>   ANR in export naming (long duplicate names looped on the main thread), one bad song no longer ends an export or
>   leaves a part-written file, .lrc digits in Bangla, KuGou credit-only answers, automix decode cancellation and
>   time budget, no-fade after a seek, stale hand-over and stuck readout, a planner crash below 30 BPM, the QR image
>   share that did nothing, the language sheet reopening, an a11y gate that skipped full-width rows, English left in
>   Bangla (artist share, listening time, On this phone). A bot check on every route is now its own state ("YouTube
>   is asking this network to prove it isn't a bot", Try again, Play your copy) from a typed ChallengeRequired;
>   failed lookups are no longer retried by the player; a ChallengeProvider/PoToken port in :source:youtube ships
>   only its no-op. Perf limits 2000 ms cold start, 200 ms frame p90. Plan: docs/plan/PASS2_PLAN.md.

**Next step**, replacing its first sentence:
> Maintainer pushes `beta/pass2-review`; CI, Secret scan and Device screens green; Record
> screenshots for the bot-check and changed baselines, inspected and committed; then pass 3 (review of pass 2,
> SITARA100 remaining items), then the owner's on-device pass of REPORT_v100's "not verified" list plus: the
> bot-check state on a network YouTube actually checks, Play your copy, the QR image share, the language switch.

**Session log**, appended:
> 2026-10-25 HH:MMZ Claude Code / Opus 5.5 (SITARA100 pass 2): plan docs/plan/PASS2_PLAN.md; N commits on
> beta/pass2-review (review fixes E1-E7, K1, S1, A1-A11, U1-U7; bot-check state, ChallengeRequired, no-retry policy,
> ChallengeProvider port; perf thresholds); no local builds; awaiting the maintainer's push and CI.

---

## Order and commits (one step each, tests first)

1. `docs(plan): PASS2_PLAN` (this file).
2. H/M review fixes: E1 → U1 → E2 → E3 → A1 → A2 → A3 → U3 (gate, then one commit per row family it flags) → U2 →
   U5 + U4 → E4. **Checkpoint 1**: stop; the maintainer pushes and reports CI.
3. The Astra items (X4, X5, X6, X9, X10, X11, X13, X14, X15) and the L review fixes (E5-E7, K1, S1, A4-A11, U6, U7),
   grouped by file.
4. Bot check: api failure types → route refusals → ChallengeProvider port → load error policy → engine/session failure
   kind + WordedErrors → OwnCopy → UI + strings (en/bn) + interaction tests + screenshot cases → ARCHITECTURE.
   **Checkpoint 2**: stop; the maintainer pushes, reports CI and records the new baselines.
5. `perf: tighten thresholds` with the test, and X17 (all five cold starts must be measured).
6. Report addendum `docs/reports/REPORT_v100.md` → "Pass 2" section (fixes, tests, not verified), PROJECT_BRAIN.
   gitleaks over the branch before each checkpoint. Baselines from the Record screenshots run get their own
   `test(screenshots)` commit after inspection.

## Next (after pass 3)

- Automix analysis of a stream cannot cut short one blocking extractor read (`setDataSource(url)`,
  `readSampleData`) on a stalled connection; the budget and cancellation act between reads. Fix: feed streams through
  a closable, time-bounded `MediaDataSource` (ranged reads with their own buffer, closed from the cancellation path),
  with a test using a blocking source. Pass 3 (DeepSeek) finding 4, kept open on purpose.
- `matchDb` with levelling on (section 1c note): an ear check on a phone before any change.

## Verification

- Locally, without Gradle: `git diff --check`; `python3 -m unittest` in `tools/` (perf gate); gitleaks; a scripted
  en/bn key and argument parity check over `res/values*/strings.xml` (the same one TranslationsTest does).
- In CI after the maintainer's push:
  - `ci.yml`: ktlint, unit tests (including every test named above), Roborazzi verify.
  - `screenshots.yml` records the new and changed baselines. The expected pixel changes are the bot-check cases, the
    automix readout plural, the Stats listening time in Bangla, On this phone in Bangla, any rows that grew to 48 dp,
    and the artist share sheet subtitle.
  - Device screens: the automix check and the perf gate at the new limits.
- On a phone (owner): a network YouTube bot-checks (a VPN exit or data-centre IP) shows the new state, Try again does
  one lookup, and Play your copy plays a matching download or local file. Also the QR image share and the language
  switch.
