# Sitara 1.0.0: pass 2 review and execution plan

Reviewed baseline: `7440774f2f2ac6442b9999267e67d21545a495da`, against the original frozen requirements, PHASE_C_PLAN and SITARA100_PLAN. The original requirements define acceptance. No tag or release is authorized.

## Requirement audit

References below identify baseline source or tests. “Met” means implementation and existing evidence are present; it does not assert fresh execution or real-phone acceptance.

| Slice / requirement | Status | Evidence and remaining work |
|---|---|---|
| c5 tagged downloaded audio, artwork and lyrics in SAF folders | partly | `app/src/main/kotlin/app/sitara/music/DownloadExports.kt:85` exports Opus/MP4 and cached lyrics; `core/data/src/test/kotlin/app/sitara/music/core/data/export/ExportFormatsTest.kt:42` reads tags. Naming, malformed files, read failures and source consistency need fixes below. |
| c5 incomplete downloads rejected, individual failures explained | partly | `core/player/src/main/kotlin/app/sitara/music/core/player/WholeDownload.kt:19` checks initial completeness; reads at line 55 can still throw. `core/model/src/main/kotlin/app/sitara/music/core/model/Downloads.kt:35` keeps only skipped counts, not reasons. |
| c5 versioned backup, order and duplicates, corrupt-input atomicity | partly | `core/data/src/main/kotlin/app/sitara/music/core/data/backup/LibraryBackups.kt:79` validates before restoration; `core/data/src/test/kotlin/app/sitara/music/core/data/backup/LibraryBackupsTest.kt:85` checks 1,000 items. Restore at line 154 deduplicates playlist songs; playlist membership cannot represent occurrences. |
| c6 more providers, picker and fallback | partly | `app/src/main/kotlin/app/sitara/music/SitaraApplication.kt:98` wires three sources; `source/lyrics/src/main/kotlin/app/sitara/music/source/lyrics/LyricsSources.kt:43` ranks and remembers choices. `KugouLyricsProvider.kt:143` accepts artist substrings. |
| c6 opt-in translation, languages, caching and errors | partly | `app/src/main/kotlin/app/sitara/music/AppViewModel.kt:272` implements opt-in translation; `source/lyrics/src/main/kotlin/app/sitara/music/source/lyrics/MyMemoryTranslator.kt:49` caches. A single line can exceed the provider's 500-byte limit at line 111. |
| c6 lyric cards and complex-script fixtures | met | `feature/player/src/main/kotlin/app/sitara/music/feature/player/LyricShare.kt:97` selects lines and shares credited artwork cards; `app/src/testDebug/kotlin/app/sitara/music/ScreenshotTest.kt:397` includes cards and Bangla/Hindi/Urdu fixtures. Actual device sharing remains to verify. |
| c7 tempo and beats from decoded audio, cached per song | partly | `core/player/src/main/kotlin/app/sitara/music/core/player/automix/BeatTracker.kt:57` and its fixture tests implement estimation; `SongAnalyser.kt:79` prevents reloading persisted successes after memory eviction. Disable/cancellation needs work. |
| c7 beat-aligned, whole-bar transitions | partly | `core/player/src/main/kotlin/app/sitara/music/core/player/automix/AutomixPlanner.kt:57` plans bar boundaries, but `Crossfader.kt:203` starts the outgoing tail before incoming playback at line 224. Equal tempos bypass correction at line 240. |
| c7 loudness matching and cancellation | partly | `AutomixPlanner.kt:49` compares raw levels although normalisation and trim remain active. `Crossfader.kt:109` exempts subsequent incoming-item seeks; line 115 ignores active-blend queue edits. |
| c8 widget and Android Auto | met | `app/src/main/kotlin/app/sitara/music/widget/SitaraWidget.kt:193` preserves controls; `core/player/src/main/kotlin/app/sitara/music/core/player/LibraryBrowser.kt:175` preserves browse/download/search. Keep minified widget and service regressions. |
| c8 opt-in Last.fm / ListenBrainz and offline outbox | met | `app/src/main/kotlin/app/sitara/music/Scrobbling.kt:50` routes listens; `core/data/src/main/kotlin/app/sitara/music/core/data/scrobble/ScrobbleOutbox.kt:35` persists deduplication/retries. Live authorized-account acceptance remains unverified. |
| c9 YouTube, Spotify, M3U/CSV imports and review | partly | `core/data/src/main/kotlin/app/sitara/music/core/data/imports/PlaylistImporter.kt:148` reads/matches sources; `source/spotify/src/main/kotlin/app/sitara/music/source/spotify/SpotifyEmbedReader.kt:34` reads public embeds. Partial-source disclosure disappears on completion. |
| c9 interruption/resume without duplicate imports | partly | `core/data/src/main/kotlin/app/sitara/music/core/data/imports/ImportDao.kt:83` records progress, but finish at line 103 trusts a stale job and concurrent finishes can create two playlists. Existing tests do not reopen an on-disk database. |
| c9 network quality and format readout | met | `app/src/main/kotlin/app/sitara/music/SitaraApplication.kt:128`, `app/src/main/kotlin/app/sitara/music/StreamFormats.kt:25` and `app/src/testDebug/kotlin/app/sitara/music/PlaybackQualityInteractionTest.kt:60`. Preserve behavior. |
| c10 palettes | met | `core/designsystem/src/test/kotlin/app/sitara/music/core/designsystem/ThemeContractTest.kt` checks preset contrast; `app/src/testDebug/kotlin/app/sitara/music/PaletteSettingTest.kt` checks selection. |
| c10 previews and QR sharing | partly | `feature/library/src/main/kotlin/app/sitara/music/feature/library/CollectionPreviewSheet.kt:49` lacks Save and treats Gone as loading. `core/designsystem/src/main/kotlin/app/sitara/music/core/designsystem/QrShare.kt:68` has an unscrollable action layout. `app/src/main/kotlin/app/sitara/music/SitaraShell.kt:538` launches image work in the dismissed target's scope. |
| c10 Bangla and RTL | partly | Resource translations and fixtures exist; `core/model/src/main/kotlin/app/sitara/music/core/model/LocalSongs.kt:56` and `ShareLinks.kt:16` still generate English UI labels. `app/src/test/kotlin/app/sitara/music/TranslationsTest.kt:38` validates only the other plural branch. |
| c10 accessibility, 48 dp, 200% text | partly | `app/src/testDebug/kotlin/app/sitara/music/AccessibilityGateTest.kt:106` exempts controls touching top/left edges; coverage omits populated results and important sheets. Gesture-free song actions and expanded journeys are needed. |
| c10 predictive back | partly | `feature/player/src/main/kotlin/app/sitara/music/feature/player/PlayerSheet.kt:112` resets cancelled progress immediately instead of springing back. Completed exit behavior already has tests. |
| c10 recorded baseline profiles and performance gates | partly | `app/src/main/baseline-prof.txt:4` contains broad handwritten rules. `tools/perf_gate.py:44` measures only Home and accepts incomplete launch samples. Recorded journeys and independent Library measurements are missing. |

## Bugs and risks, in execution order

1. **P1 export naming:** collision suffixes are truncated away (`DownloadExports.kt:94`, `ExportNames.kt:8`), causing an infinite candidate loop for long common prefixes. Reserve suffix/extension space and respect Unicode byte lengths.
2. **P1 export integrity:** read eviction aborts the batch as a folder failure (`DownloadExports.kt:144`); parser errors copy malformed bytes as a success (`:99-111`), sometimes WebM under an Opus extension. Validate/stage before destination writes; retain typed per-song failures.
3. **P2 export parser/source acceptance:** reject out-of-bounds known WebM lengths (`WebmReader.kt:158`); keep one selected lyrics row; improve independent container tests and terminal UI feedback.
4. **P2 backup duplicates:** playlist membership uses track identity, restore/import deduplicate, and UI keys/removal assume uniqueness. Add occurrence identity throughout the affected paths. A settings-write failure after restoring Room must not say the library was untouched (`app/src/main/kotlin/app/sitara/music/Backups.kt:57`).
5. **P2 lyrics:** reject unrelated substring artists; split oversized translation lines without breaking Unicode or losing original line structure.
6. **P1 automix lifecycle/timing:** consume only the expected internal seek, cancel on all subsequent user changes, and start the audible overlap at actual prepared transport positions. Current frozen fake positions do not establish beat alignment.
7. **P2 automix analysis/levels:** fix 64-song eviction reuse, cancel disabled/stale work, bound decoder stalls and remote reads, and account for normalization/trim when matching levels.
8. **P2 imports:** make completion transactional and idempotent; preserve partial-Spotify disclosure, ordered occurrences and process-restored review choices. Add validated Spotify VIEW routing and Exportify coverage.
9. **P2 finish:** complete preview actions/error states, resilient QR sharing, remaining localized labels, accessibility journeys and cancelled-back animation.
10. **P2 performance:** generate profiles from real journeys and fail closed on invalid or incomplete startup/scroll measurements. Preserve the minified widget gate.

## Approved implementation decisions

- Work on the existing main tree in small tested commits. Every commit has the pass 2 trailer and the configured repository identity. No tag or release; versionName remains 1.0.0 and versionCode 23.
- Room 11 to 12 introduces generated playlist entry IDs; normal Add remains unique, while append/import/backup/save-queue preserve occurrences. Backup format 2 accepts format 1 on restore and prevents old readers silently discarding repeated entries.
- Exports distinguish per-song failures from destination failures, validate/stage before publication, select one lyric source, and expose worded terminal results.
- Automix owns explicit transition generations and cancellation, transport readiness, post-processing level matching capped at 6 dB, and analysis jobs. Use 8/4/16 bars within 6-16 seconds or the plain-crossfade fallback; same-album playback remains gapless.
- Recorded profiles use a test-only minified benchmark variant. Startup requires five valid cold launches; Home and Library scrolling are independently checked. Calibrate ceilings from three comparable runs with 30% headroom.
- New runtime dependencies require necessity; benchmark dependencies and fixture wiring remain test-only. Never invent unsupported service access or real-phone acceptance.

## Execution checklist

- [x] c5 export safety, source selection, reasons, UI and independent format tests.
- [x] c5 occurrence migration, backups, save queue, individual reorder/removal and partial settings outcome.
- [x] c6 artist matching and Unicode-safe translation chunks.
- [x] c7 transition lifecycle, readiness, level matching, cache reuse and bounded cancellation.
- [x] c8 preserved service/widget/outbox checks.
- [x] c9 idempotent completion, persisted truncation, reopened jobs, routing and CSV tests.
- [x] c10 previews, QR lifecycle, labels/plurals, accessibility, back cancellation and recorded profiles/perf gates.
- [x] CI-recorded screenshot baselines reviewed; README/screenshots, CHANGELOG, PARITY, report and project handoff updated.
- [x] Local build/unit tests and required secret/content scans; reviewed implementation CI/Secret scan/Device screens green, with an inspected installable candidate. Every final-main update remains subject to the same exact-revision workflows.

## Verification record

Review-only checks: 21 Python tests passed; required gitleaks range scan passed. Baseline CI 40021938054, Secret scan 40021937896 and Device screens 40021937869 succeeded for the reviewed SHA. Implementation checks are recorded as work proceeds; these baseline runs do not certify pass 2.

Pass 2 implementation verification (2026-10-26): full local unit suite 1,225 tests, zero failures/errors/skips, and debug assembly passed. Lint and 38 Python tests passed. Benchmark, descriptor-preserving profile and normal release builds passed, including strict binary profile decoding. Independent review findings on stable occurrence removal, automix preparation/rebuffering/tempo matching, profile descriptor portability/environment provenance and repeat-export stale sidecars were repaired with regressions. CI-recorded screenshots and profiles plus measured calibration are complete; final delivery evidence follows in the pass report.

Recorded-profile verification: run 40251883053 on `8e15209` passed source-name collection, complete timing validation and strict normal-release binary coverage. Imported all 2,782 rules unchanged after reviewing all journey captures. Screenshot and profile imports are complete. Calibration runs 40254420441, 40254423993 and 40254899866 on 600825c share a complete environment and passed the generated ceilings (2,282 ms startup, 195 ms Home p90, 260 ms Library p90). Exact-final-head delivery remains the last gate.

Device-driven c7 correction: repeated seek buffering is reproduced by an advancing-clock regression and compensated with measured residual error. Independent review found outgoing buffering could pass the boundary check; a second RED regression now verifies no claim or retained attenuation. Full local suite now 1,227 tests, no failures/errors/skips, plus debug assembly; updated real-device verification remains mandatory.

Variable-delay correction: real traces rejected the fixed-delay compensation. The new regression failed before the single-seek/bounded-steering fix; retries advance to later bars. All 32 crossfader tests and 1,228 total unit tests pass with zero failures/errors/skips, plus debug assembly, 39 host checks and lint. Device proof remains required.

Focused device proof: 40260046351 on `4b5e5ab` passed both 126 BPM region checks and 100 ready transport samples with 0.0439-beat maximum phase error. The final scoped source review found no required remaining production changes; earlier bounded fallback remains permitted. Full device/candidate and exact-final-head delivery gates remain.

Delivery evidence: CI 40260044091, Secret scan 40260044099 and Device screens 40260044122 passed on `4b5e5ab`; candidate identity/signature verified. Full-device automix 100 samples/0.0486 beats, widget 501 ms, profile coverage and calibrated performance all passed. Artifact review found one late Pixel Launcher ANR obscuring Home; capture publication now rechecks the hierarchy after each image, with four RED-to-GREEN regressions and 43 passing host tests. Final-main workflows revalidate this capture correction.
