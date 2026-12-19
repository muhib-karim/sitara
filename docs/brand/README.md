# Sitara identity: Acoustic Orbital Mark v8.0.0

Sitara's visual mark pairs a **Carbon Studio Obsidian field** (`#08080A` / `#111114`) with a flat, architectural **Ivory Split-Orbital Acoustic Emblem** (`#F5F5F7`) — two opposed arc wedges surrounding a centered acoustic pupil along a diagonal orbital gap. Zero plastic bevels, neon drop shadows, or generic gradient blobs.

## Unified brand assets

| Surface | Canonical source | Notes |
| --- | --- | --- |
| Android adaptive & TV icons | `app/src/main/res/drawable/ic_launcher_{background,foreground,monochrome}.xml`, `tv_banner.xml` | `108dp` vector layers (`#08080A` background, `#F5F5F7` foreground, `#FFFFFF` monochrome within the `[18..90]` safe zone) + `320x180dp` Android TV Leanback banner. |
| Master square mark & SVG favicon | `docs/assets/brand/logo.svg`, `docs/assets/icon.svg`, `site/assets/icon.svg`, `.github/assets/logo.svg`, `docs/brand/sitara-logo.svg` | Clean flat `#F5F5F7` split-orbital vector mark (`108x108` / `256x256`). |
| High-resolution PNG icon | `docs/assets/brand/logo.png`, `docs/assets/icon-512.png`, `site/assets/icon-512.png` | `512x512` crisp PNG export (`21,948 B`). |
| Editorial multi-device banner | `docs/assets/brand/banner-{dark,light}.png`, `docs/assets/brand/banner.png`, `docs/assets/banner.png`, `.github/assets/banner.png` | `3200x1040` (2× HiDPI) adaptive Carbon Studio & Archival Gallery Paper v8.0.0 banners rendered with Inter, DejaVu Sans Mono & Noto Sans Bengali. |
| Architecture poster | `docs/assets/brand/poster.png` | `3200x2480` (2× HiDPI) eight-surface v8.0.0 blueprint detailing iOS & iPadOS, Android Phone/Tablet/Auto, Android TV, Desktop & Big-Picture TV, Web Studio PWA & `site/tv/`, and `rust/sitara-core` (`262,573 B` WASM). |
| Benchmark & compaction chart | `docs/assets/brand/benchmarks.png` | `3200x1520` (2× HiDPI) measured Colab & GitHub Actions speedup bars + `68,509 → 32,789` (`−52.1%`) full-codebase compaction breakdown. |
| Action pills | `docs/assets/brand/btn-{site,studio,quickstart,features}.svg` | Carbon Studio `#111114` and Ivory `#F5F5F7` pill navigation controls (`rx=19.25`, `40px` tall; `Download v8.0`) for `README.md`. |
| Deterministic photography covers | `site/assets/covers/cover_{01..10}.jpg`, `desktop/src/main/resources/covers/`, `app/src/debug/assets/covers/` | `10` bespoke `512x512` editorial photographs (excluded cleanly from `app-release-unsigned.apk`). |

## Typography provenance

Bundled app and self-hosted web fonts (`app`, `site/assets/fonts/`) use static instances of the official **Inter 4.001** typeface (`inter_{regular,medium,semibold,bold}.ttf`, `inter_display_{bold,extrabold}.ttf`, project https://github.com/rsms/inter) under the SIL Open Font License (`OFL.txt`).

No competitor font, image, logo, or source file is shipped.
