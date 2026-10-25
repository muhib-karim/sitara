# SITARA100 pass 3 — DeepSeek review of pass 2

Scope: `git diff main..HEAD`, read in the working tree. No Gradle, build, emulator or network was run. Line numbers are at `HEAD`.

## Findings

### 1. medium — a bot check met only on a client route is reported as a song failure
`source/youtube/src/main/kotlin/app/sitara/music/source/youtube/ClientStreamResolver.kt:55`

The client routes classify only the JSON `playabilityStatus` (`:56-58`). Exceptions thrown by the request itself are not passed through `refusalOf`: `YoutubeStreamHelper.getIosPlayerResponse` / `getVisionOsPlayerResponse` use NewPipe's downloader, which throws `ReCaptchaException` (HTTP 429) or `SignInConfirmNotBotException` for a bot check before any `playabilityStatus` exists. Those escape as plain exceptions, so `streamFailureOf` sees no `Refusal.CHALLENGE` from that route (`source/api/.../StreamFailures.kt:38-41`). If the full-extraction route failed with `OTHER` (a timeout, a parse error) but the iOS/visionOS request hit the check, the chain reports `StreamFailure.Other` and Now Playing says “Couldn’t play this song” instead of the bot-check state. This is the reverse of the mapping the pass set out to guarantee.

**Fix:** wrap the `runInterruptible` call in the same mapping as `YouTubeStreamResolver` (`YouTubeStreamResolver.kt:22-31`), rethrowing `CancellationException`/`InterruptedIOException` and passing everything else to `refusalOf(id, e)`; add a `ClientStreamResolverTest` case whose `playerResponse` lambda throws `ReCaptchaException` and whose `refusal` is `CHALLENGE`.

### 2. medium — a removed/unavailable video is classed OTHER although the rule needs it as SONG
`source/youtube/src/main/kotlin/app/sitara/music/source/youtube/RouteRefusals.kt:21, 46-47` (and the tests at `RouteRefusalsTest.kt:32-35`)

`refusalOf`’s KDoc says “a private, age-restricted, region-blocked, paid or **removed** song is the song’s”, but `ContentNotAvailableException` is not mapped, `SONG_UNPLAYABLE` has no “unavailable”/“removed”, and the test asserts `ContentNotAvailableException` -> `OTHER` (plus `UNPLAYABLE` with no known reason and `ERROR "Video unavailable"` -> `OTHER`). Combined with `streamFailureOf` (`StreamFailures.kt:38-41`), one route reporting a challenge and another reporting “video unavailable” yields `ChallengeRequired`, so a removed song is shown as “YouTube is asking this network to prove it isn’t a bot”.

**Fix:** add `is ContentNotAvailableException` to the `Refusal.SONG` branch (before the generic fallback), add `"unavailable"`, `"removed"`, `"no longer available"` to `SONG_UNPLAYABLE`, and update `RouteRefusalsTest` so removed/unavailable is `SONG` and a bare unknown reason stays `OTHER`.

### 3. medium — `ownCopy` can offer a different recording of a same-named song
`core/data/src/main/kotlin/app/sitara/music/core/data/imports/OwnCopy.kt:17-19`, with `MatchScore.kt:15-18, 24-31`

Duration carries only `DURATION_WEIGHT = 0.1`. With an exact title and artist, any duration mismatch still scores 0.9 (0.6 + 0.3 + 0), above `CONFIDENT = 0.8`. `cleanTitle` strips bracketed notes, so a local “Song (Live)” or “Song (Acoustic)” and the studio YouTube track score 0.9 even if they are minutes apart. Tapping “Play your copy” then plays a different recording. `OwnCopyTest` only covers near titles and equal durations, so it does not catch this.

**Fix:** in `ownCopy` (not in the importer) reject candidates when both durations are known and differ by more than a few seconds, or add a stricter copy-score that weights duration; add a test with a same-title live version whose duration differs by ≥ 30 s.

### 4. low — the decode budget and cancellation cannot interrupt a blocking extractor read
`core/player/src/main/kotlin/app/sitara/music/core/player/automix/MediaCodecRegionDecoder.kt:46-52, 108-113`

`DecodeBudget.allows()` is only consulted between `dequeue*`/`readSampleData` calls. For a remote stream, `MediaExtractor.setDataSource(url, …)` (`:52`) and `extractor.readSampleData` (`:113`) can block on a stalled connection for far longer than `DECODE_BUDGET_MS`; cancelling the analysis (skip, Automix off, service destroy) does not close that read, so the decode keeps holding the `SongAnalyser` mutex and the IO thread. The “stops decoding at once / after 20 s” claim therefore holds only between I/O calls. `DecodeBudgetTest` tests only the budget object, never `decodeSide`, so the cancellation claim has no regression test.

**Fix:** feed remote streams through a time-bounded, closable `MediaDataSource` (or a dedicated thread whose extractor is released/closed on cancellation) and add a test with a blocking source that asserts the decode returns shortly after cancellation. At minimum, document the residual blocking read in the KDoc so the guarantee is not overstated.

### 5. low — a failed `.lrc` write leaves a truncated sidecar
`app/src/main/kotlin/app/sitara/music/DownloadExports.kt:171`

The song file is deleted when a write throws (`:150-160`), but the sidecar write has no such guard. A drive that fills up or a grant revoked during `folder.write(lrc)` leaves a short `.lrc` under its final name and then aborts the export as `FOLDER_UNWRITABLE`, the same “looks complete” problem the song path was fixed for.

**Fix:** wrap the `.lrc` write like the song write (`try { … } catch (e: Throwable) { runCatching { folder.delete(lrc) }; throw e }`) and add a test that fails the lrc write and asserts no `.lrc` remains.

## Areas checked clean

- **Strings en/bn:** every module’s `values/` and `values-bn/` have identical keys and identical placeholder sets (scripted key/`%s`/`%d` comparison). No missing keys or wrong placeholders; the new Automix plural is used through `pluralStringResource` with the same `%1$d` in both files.
- **ChallengeProvider / token handling:** `NoChallengeProvider` returns null; `newPipeTokensFor` yields no NewPipe provider at all for it; `freshToken` rejects expired tokens; `ChallengeToken.toString` is redacted; nothing in the port caches or writes a token. The only token copy outside it is the `pot` query parameter appended to the in-memory stream URL (`ClientStreamResolver.kt:64-66`), which this code does not log or persist.
- **Media3 `LoadErrorHandlingPolicy`:** `StreamLoadErrorPolicy.getRetryDelayMsFor` is the correct 1.10.1 override, `C.TIME_UNSET` is the correct no-retry answer, the policy is installed on both players’ shared media source factory, and `StreamUriResolver` preserves `StreamUnavailableException` in the cause chain so both the policy and `playbackFailureOf` can find it.
- **Wrong exception mapping:** apart from findings 1–2, the NewPipe/JSON mappings (private, age, region, premium, paid, terminated -> SONG; bot/429 -> CHALLENGE; everything else -> OTHER) and the challenge-plus-song precedence in `streamFailureOf` are consistent.
- **Compile-level review:** the new `PlayerActions.playOwnCopy` is implemented by every implementer (`None`, `AppViewModel`, `DemoPlayer`; test fakes delegate to `None`); `LocalLabels` is threaded through every `groups` call; the `ChallengeToken`/`PoTokenResult` and `LoadErrorInfo` signatures match Media3 1.10.1 / NewPipe 0.26.5 as used elsewhere; no missing imports or mismatched signatures found by inspection.
- **Coroutine/threading in `SongAnalyser`:** the enabled-off cancellation, `asked` release, identity-checked `jobs` cleanup and `followAgain` path are main-thread confined and covered by tests; no new defect found there.
