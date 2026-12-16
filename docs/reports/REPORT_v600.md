# v6.0.0 Release Report: Seven-Surface Carbon Studio Redesign, Living-Room TV Apps & 32/32 Visual QA

Date: 2026-12-16. Baseline: `v5.0.0` (`036fafc`). Release train: **Sitara v6.0.0** across **Android Phone & Auto** (`:app` `versionCode = 60`, `versionName = "6.0.0"`), **Android Tablet**, **Android TV Leanback** (`SitaraTvActivity` / `SitaraTvShell`), **Desktop** (macOS, Windows, Linux `:desktop` `packageVersion = "6.0.0"`), **Desktop Big-Picture TV Mode** (`DesktopTvMode`), **Homepage & WebGL2 Web Studio PWA** (`site/`, `site/studio/`, `sitara-studio-v9`), and the dedicated **Smart TV 10-Foot Web App** (`site/tv/`).

## Summary Outcomes

1. **Carbon Studio & Archival Gallery Paper Design System**:
   - Replaced decorative chrome with an intentional **Carbon Studio** dark palette (`#08080A` canvas, `#111114` / `#18181C` elevated surfaces, `0.5dp–1px` neutral hairlines, flat `#F5F5F7` acoustic crescent mark, ivory primary controls with `#F5B841` focus/selection highlights) paired with **Archival Gallery Paper** light surfaces (`#F6F5F2` canvas, `#FFFFFF` cards, `#111113` ink, `#874B00` high-contrast amber links/accents passing WCAG AA `>= 4.5:1`).
   - Shipped `10` deterministic `512x512` editorial photographic covers across Web (`site/assets/covers/`), Desktop (`desktop/src/main/resources/covers/`), and Android debug builds (`app/src/debug/assets/covers/`), stripped cleanly out of the R8 release APK (`RELEASE_COVERS=0`).
   - Updated the flat ivory split-orbital acoustic mark consistently across vector drawables (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml` kept inside the `[18..90]` adaptive safe zone, `tv_banner.xml`), Web/Desktop SVGs, `512x512` PNGs (`21,948 B`), `1600x520` multi-device banner (`316,207 B`), and `1600x1240` architecture poster (`449,388 B`).

2. **Living-Room & Large-Screen Expansion Across Every Stack**:
   - **Android TV Leanback (`SitaraTvActivity` / `SitaraTvShell`)**: Native 10-foot rail navigation, D-Pad spatial focus engine, featured hero stage, horizontal shelf browsing (`New releases`, `Trending`, `Listen again`, `Jump back in`), Library/Search/Connect views, and `1080p` Cinema Lyrics stage (`tv_home_dark.png`, `tv_cinema_dark.png`).
   - **Desktop Big-Picture TV Mode (`DesktopTvMode`)**: Full-screen living-room Skiko SkSL UI with keyboard/remote navigation (`desktop_tv_bigpicture.png`), alongside the 3-pane desktop workstation (`desktop_home_stage`, `desktop_cinema_lyrics`, `desktop_signal_path`, `desktop_equalizer`, `desktop_poster_studio`, `desktop_taste_dna`).
   - **Smart TV 10-Foot Web App (`site/tv/`)**: Standalone `1920x1080` D-Pad & Gamepad TV web experience (`index.html`, `tv.css`, `tv.js`) with live arrow-key navigation (`ArrowRight`, `Enter`, `Escape`) and WebGL2 Cinema stage (`tv_web_home_1080p.png`, `tv_web_cinema_1080p.png`).
   - **Adaptive Tablet Home & Navigation Rail**: Bottom-end compact MiniPlayer with left navigation rail (`tablet_home_dark.png`) tuned to keep browse shelves clear above docked playback controls.

3. **Strict Production & Test Footprint (Measured at v6.0.0)**:
   - Core & Sources (`core/*/src/main` + `source/*/src/main`): `44` files (`7,589` lines)
   - Android UI (`app/src/main` + `feature/*/src/main`): `17` files (`7,465` lines)
   - Desktop (`desktop/src/main`): `13` files (`6,671` lines)
   - Web (`site/` HTML/CSS/JS, excl. `site/studio/pkg/`): `15` files (`5,335` lines)
   - **Strict `main` production (`.kt/.js/.css/.html`)**: **`89` files, `27,060` lines** · **`7,301` Rust lines** (`10` files incl. `include/sitara_core.h`) · **`23,531` Kotlin test lines** (`169` test files)

## Verified Cloud Benchmarks

Measured after edits on Colab (`sitara-v6-desktop-web`) via OpenJDK 21 live `JniProbe` (`libsitara_core.so`, `JNI_BACKEND=Rust Native SIMD`) and Node v22 (`node rust/sitara-core/bench/bench_parity.mjs` in `wasm-node` and `SITARA_FORCE_JS=1`):

| Operation | Baseline | Sitara v6.0.0 (`wasm-node` / JNI) | Result |
| --- | --- | --- | --- |
| **100k OpenJDK 21 JNI Search** (`SitaraNativeCore` + Linux `.so`) | `891,365.84 µs` *(JVM `FuzzySearch`)* · `17,635.40 µs` *(JVM `contains`)* | **`1.82 µs`** | **`490,165.4×`** *(vs Fuzzy)* |
| **10k Rust WASM Fuzzy Search** (`wasm-node`) | `25,113.35 µs` *(unindexed JS)* · `1,129.44 µs` *(legacy)* | **`4.41 µs`** | **`5,693.85×`** |
| **100k Rust WASM 3-Gram Search** (`wasm-node`) | `10,486.59 µs` *(linear scan)* · `8.06 µs/op` *(JS 3-gram)* | **`4.17 µs`** | **`2,513.12×`** |
| **48x48 OKLCH Palette Extraction** (`wasm-node` vs pure JS) | `673.93 µs/op` *(pure JS)* | **`69.24 µs/op`** | **`9.73×`** |
| **32x256-pt Radix-2 FFT + LUFS + Beat** (`wasm-node`) | `678.62 µs/op` *(JS)* | **`330.57 µs/op`** | **`2.05×`** |
| **Bangla 6-Script Transliteration** (`wasm-node` vs JS) | `2.62 µs/op` *(pure JS)* | **`2.00 µs/op`** | Zero-alloc |
| **Live JNI Studio DSP + 24-band Spectrum** | — | **`spec_len=28`, `rms=0.16825014`** | `HarmonicKey(8A, A minor, 176)` |

## Multi-Platform Packaging & Verification Matrix

- **Kotlin Lint (`ktlint 1.8.0`)**: `0` errors across all Android (`app`, `core`, `feature`, `source`), Desktop (`desktop/src/**/*.kt`), and Gradle `.kts` files (`KTLINT_FULL_OK`).
- **JS Syntax & WASM Parity**: `node --check` passed on all `8` Web scripts (`site/shared.js`, `site/app.js`, `site/tv/tv.js`, `site/studio/{sitara-core-bridge,shader,poster,studio,sw}.js`); `bench_parity.mjs` reported `PARITY_OK` in both pure JS and `wasm-node`.
- **16 Non-Desktop Module Suites (`sitara-v6-android`)**: **`946 / 946` PASS** (`fail=0, err=0, skip=0`).
- **Desktop Suite & Packages (`sitara-v6-desktop-web`)**: **`23 / 23` PASS** `:desktop:test` (`fail=0, err=0, skip=0`); **`7 / 7`** `2880x1800` HiDPI renders; **`Sitara-linux-x64-6.0.0.jar`** (`44,627,768` B) and **`sitara_6.0.0_amd64.deb`** (`61,473,444` B).
- **Android App, Roborazzi & APKs (`sitara-v6-android`)**: **`515 / 515` PASS** (`fail=0, err=0, skip=0`) across `:app:testDebugUnitTest` + `:app:verifyRoborazziDebug` with **`204`** Roborazzi PNG baselines; **`sitara-v6.0.0.apk`** (`6,679,497` B unsigned R8 APK w/ 3 ABIs & `RELEASE_COVERS=0`; debug APK `26,531,910` B).
- **Native & WASM Archives**: `sitara-core-native-v6.0.0.tar.gz` (`1,499,073` B) and `sitara-core-wasm-v6.0.0.tar.gz` (`142,540` B, containing `308,443` B `sitara_core_bg.wasm`), verified with `sha256sum -c SHA256SUMS`.
- **Playwright Chromium Web + Smart TV Audit (`sitara-v6-desktop-web`)**: `WEB_AUDIT_GREEN backend=wasm-web gl_home=True gl_studio=True overflows=(0,0,0,0,0) errors=0 fails=0` across Homepage desktop & mobile, Web Studio desktop & mobile, and Smart TV `1080p` (`ArrowRight`/`Enter`/`Escape` D-Pad transitions verified live).
- **Independent Visual QA Loop (Achieved 32/32 PASS · 0 POLISH · 0 FAIL)**:
  - Progression across iterative subagent pixel/visual audits: Pass 1 (`10 PASS · 14 POLISH · 8 FAIL`) -> Pass 2 (`15 PASS · 11 POLISH · 6 FAIL`) -> Pass 3 (`22 PASS · 9 POLISH · 1 FAIL`) -> Pass 4 (`27 PASS · 2 POLISH · 3 FAIL`) -> Pass 5 (`29 PASS · 2 POLISH · 1 FAIL`) -> Pass 6 (`32 / 32 PASS · 0 POLISH · 0 FAIL`).
  - Key fixes verified cleanly at pixel level: zero-drift DOM-aligned EQ curve centers on Web Studio (`<= 0.75 CSS px` across all 10 bands), un-dimmed right cards on TV shelves, exact Desktop karaoke word sweep boundaries without trailing-space leakage into `"down"`, top-3 anchor (`active <= 3`) keeping line 0 unclipped in Android lyrics, compact tablet shelves leaving `28px` clearance above the bottom-right MiniPlayer, `104px` bottom breathing room on Android Equalizer, safe `67px` TV overscan margin under `New releases`, full-bleed unclipped console framing in scrolled Homepage capture, and zero orphan wraps in `poster.png`.
- **Security & Schema Integrity**: `gitleaks` reported `no leaks found`; Room schemas (`core/data/schemas/`) untouched.
