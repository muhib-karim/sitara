# Sitara — Project Brain & Session Handoff

> Single source of truth for continuing work on `muhib-karim/sitara` from any machine or agent session. Loaded automatically via `CLAUDE.md` and `AGENTS.md`.

## Current State (2026-12-16)

- **Active version**: **Sitara v5.0.0** (Android, Desktop macOS/Windows/Linux, Web Studio PWA, Rust SIMD128 + Native JNI core)
  - Android: `versionName = "5.0.0"`, `versionCode = 50` (`app/build.gradle.kts`), R8 release APK **`7.7 MiB`** (`8,028,033` B incl. `arm64-v8a`, `armeabi-v7a`, `x86_64` `libsitara_core.so`; `app-debug.apk` `26.1 MiB` / `27,405,978` B in pre-final pass)
  - Desktop: `packageVersion = "5.0.0"` (`desktop/build.gradle.kts`), `APP_VERSION = "5.0.0"`, Linux Uber JAR **`42.3 MiB`** (`44,389,840` B incl. `linux-x86_64/libsitara_core.so`), Linux `.deb` **`58.4 MiB`** (`61,242,026` B)
  - Web Studio PWA: `CACHE_NAME = "sitara-studio-v8"` (`site/studio/sw.js`), Binaryen v122 `-O4` **`308,443 B`** SIMD128 WebAssembly (`site/studio/pkg/sitara_core_bg.wasm`), self-hosted `Inter` TTF webfonts (`site/assets/fonts/`), shared `site/glass.css` & `site/shared.js`
- **GitHub repository**: `https://github.com/muhib-karim/sitara` (default branch `main`, GPL-3.0)
- **Live URLs**:
  - Homepage: `https://muhib-karim.github.io/sitara/`
  - Web Studio PWA: `https://muhib-karim.github.io/sitara/studio/`
- **Codebase Metrics (Measured at v5.0.0)**:
  - Core & Sources (`core/*/src/main` + `source/*/src/main`): `44` files, `7,560` lines
  - Android UI (`app/src/main` + `feature/*/src/main`): `15` files, `4,994` lines
  - Desktop (`desktop/src/main`): `12` files, `3,785` lines
  - Web (`site/`, excl. `site/studio/pkg/`): `12` files, `3,449` lines
  - **Strict `main` production (`.kt/.js/.css/.html`)**: `83` files, **`19,788`** lines · `+ 7,187` Rust lines (`9` files) · **`23,284`** Kotlin test lines (`168` test files)

## Verification Ledger (2026-12-16 Post-Edit v5.0.0)

- **Rust + Binaryen v122 SIMD128 WASM (`sitara-v5-rust`)**: `14/14` `cargo test --release` + `15/15` `--release --features wasm` (`29/29` PASS); Binaryen `version 122` `-O4` produced valid `308,443 B` `pkg-web` + `pkg-node` (fixing `wasm-opt 108` `__wbindgen_init_externref_table` corruption); compiled multi-OS JNI binaries (Android `arm64-v8a` `493K` / `armeabi-v7a` `355K` / `x86_64` `544K`, Linux `x86_64` `519K`, Windows `x86_64` `1.1M` `sitara_core.dll`).
- **Node v22 WASM Parity (`sitara-v5-desktop-web`)**: `bench_parity.mjs` `PARITY_OK` in `wasm-node` and `SITARA_FORCE_JS=1`: **`6,811.49×`** 10k fuzzy (`5.59 µs`), **`4,531.05×`** 100k 3-gram (`4.24 µs`), **`8.99×`** 48×48 OKLCH (`104.05 µs`), **`1.98×`** 32×256-pt FFT+LUFS+Beat (`624.41 µs`), `4.74 µs` Bangla transliteration.
- **OpenJDK 21 Live JNI Probe (`sitara-v5-desktop-web`)**: Loaded `libsitara_core.so` (`JNI_BACKEND=Rust Native SIMD`), `100k` JNI search **`2.60 µs`** (**`102,060.0×`** faster than JVM `FuzzySearch`), DSP + Spectrum (`spec_len=28`), OKLCH palette, transliteration, Camelot/BPM (`8A / A minor / 176 BPM`).
- **Gradle Module & Desktop Tests**: **`946 / 946` PASS** across `16` non-desktop modules (`0` fail/err/skip) + **`21 / 21` PASS** `:desktop:test` (`0` fail/err/skip); `ktlint 1.8.0` clean (`0` errors across Android & Desktop sources).
- **Android App + Roborazzi (`sitara-v5-android`)**: **`508 / 508` PASS** (`:app:testDebugUnitTest` + `:app:verifyRoborazziDebug`) with **`201`** fresh v5.0.0 Roborazzi PNG baselines and **`8,028,033 B`** (`7.7 MiB`) R8 Release APK.
- **Desktop & Web Playwright Audit (`sitara-v5-desktop-web`)**: **`6 / 6`** `2880×1800` Desktop renders (`desktop_home_stage`, `desktop_cinema_lyrics`, `desktop_signal_path`, `desktop_equalizer`, `desktop_poster_studio`, `desktop_taste_dna`); staged `_site/` Playwright Chromium confirmed `WEB_AUDIT_GREEN` (`backend=wasm-web`, `gl_home=True`, `gl_studio=True`, `overflows=(0,0,0,0)`, `errors=0`, `fails=0`).
- **Visual QA (3 Independent Subagent Passes)**: Pass 1 (`9 PASS · 11 POLISH · 3 FAIL`) -> resolved every contrast, truncation, haze bleed, dock clearance, and Brand Kit item -> re-audited cleanly to **`23 / 23 PASS · 0 POLISH · 0 FAIL`**.
- **Security & Hygiene**: Final post-edit staged `_site/` Playwright + clean-source `gitleaks` (`0` leaks) + Markdown link/path checks verified cleanly. Full details in [REPORT_v500.md](reports/REPORT_v500.md).

## Known Infrastructure & Hardware Follow-Ups

1. **GitHub Actions Billing Limit (Pages & Workflows)**:
   - The `muhib-karim` GitHub account's Actions spending/billing limit (`"recent account payments have failed or your spending limit needs to be increased"`) currently blocks cloud GitHub Actions runners (`Pages`, `CI`, `Release`).
   - All `v5.0.0` source, Brand Kit assets, screenshots, workflows, and release artifacts (`sitara-v5.0.0.apk`, Desktop JAR/DEB, native C-ABI/JNI archive, WASM archive, `SHA256SUMS`) are published directly via Git + GitHub Release REST API. Once account billing/spending limit is raised, trigger `pages.yml` (`workflow_dispatch`) to publish the live `site/` + `docs/` build to `https://muhib-karim.github.io/sitara/`.
2. **Real-Hardware & Residential-IP Checks**:
   - Physical phone USB DAC / Bluetooth LDAC routing, residential YouTube + SponsorBlock live latency, Android Auto head unit, Glance launcher widget, TalkBack walkthrough, native macOS `.dmg` / Windows `.msi` runtime tests, and native Bangla reviewer pass.

## Design & Engineering Invariants (Do Not Regress)

- **Android Liquid Glass Mini-Player Scrim**: Keep `Modifier.glass` ceiling at `0.92f` (`Components.kt`) and dark `dockTint = 0.86f` (`PlayerSheet.kt`) so underlying scrolled titles never bleed behind floating controls.
- **Binaryen version for `wasm-bindgen`**: Never optimize `site/studio/pkg/` or `pkg-node` with `wasm-opt` older than Binaryen v122 (old `wasm-opt 108` corrupts `__wbindgen_init_externref_table`). Always test live Node / Chromium calls alongside `SITARA_FORCE_JS=1`.
- **Desktop Light Mode / Web Light Mode AA**: Keep `site/glass.css` light `--accent: #874b00` (`--accent-bright: #8c4e00`) and Web Studio `#i-brand` on its dark Obsidian squircle for `>= 4.5:1` contrast.
- **Container JDKs under gVisor/Colab**: Pass `-XX:-UseContainerSupport` (and `-J-XX:-UseContainerSupport` for `jlink`/`javac`) so `[warning][os,container]` does not corrupt AGP `JdkImageTransform`.
- **No `BoxWithConstraints` inside `WaveformScrubber`**; no `IntrinsicSize.Min` wrapping `FlowRow` in `AudioPipelineSheet`.

## Session Log

- `2026-10-26`: `v1.0.0` released (`f3b69de`, Android APK).
- `2026-12-07`: `v3.0.0` APEX released across Android, Desktop, and Web Studio.
- `2026-12-15` – `2026-12-16`: `v4.0.0` NOVA shipped Theme Engine 4.0, Sitara Sing, Camelot DJ, Bauer Crossfeed, A–B Loop, Rust WASM/JNI, and `50.0%` LOC compaction.
- `2026-12-16`: **Sitara v5.0.0** released — upgraded Rust SIMD128 + multi-OS JNI core (`2.60 µs` / `102,060×` 100k JNI, `4.24 µs` / `4,531×` 100k WASM, Binaryen v122 `308 KB` WASM), AutoEQ headphone targets, USB DAC hardware route detection, 3 PlayerArtStyle modes, SponsorBlock, Spotify track imports + PLS/XSPF, Desktop Discord RPC, LAN Connect/Jam v2, v5.0 Jewel Obsidian Brand Kit, `23/23 PASS` Visual QA across all platforms, `1,475/1,475` Kotlin + `29/29` Rust tests, and published GitHub Release `v5.0.0`.
