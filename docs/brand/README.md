# Sitara identity: Acoustic Orbital Mark v6

Sitara's visual mark pairs a **Carbon Studio Obsidian field** (`#08080A` / `#111114`) with a flat, architectural **Ivory Split-Orbital Acoustic Emblem** (`#F5F5F7`) — two opposed arc wedges surrounding a centered acoustic pupil along a diagonal orbital gap. Zero plastic bevels, neon drop shadows, or generic gradient blobs.

## Unified brand assets

| Surface | Canonical source | Notes |
| --- | --- | --- |
| Android adaptive & TV icons | `app/src/main/res/drawable/ic_launcher_{background,foreground,monochrome}.xml`, `tv_banner.xml` | `108dp` vector layers (`#08080A` background, `#F5F5F7` foreground, `#FFFFFF` monochrome within the `[18..90]` safe zone) + `320x180dp` Android TV Leanback banner. |
| Master square mark & SVG favicon | `docs/assets/brand/logo.svg`, `docs/assets/icon.svg`, `site/assets/icon.svg`, `.github/assets/logo.svg`, `docs/brand/sitara-logo.svg` | Clean flat `#F5F5F7` split-orbital vector mark (`108x108` / `256x256`). |
| High-resolution PNG icon | `docs/assets/brand/logo.png`, `docs/assets/icon-512.png`, `site/assets/icon-512.png` | `512x512` crisp PNG export (`21,948 B`). |
| Editorial multi-device banner | `docs/assets/brand/banner.png`, `docs/assets/banner.png`, `.github/assets/banner.png` | `1600x520` Carbon Studio hero compositing verified v6.0 Android Phone Player, Desktop Stage, and Android TV Home captures (`316,207 B`). |
| Architecture poster | `docs/assets/brand/poster.png` | `1600x1240` seven-surface blueprint detailing Phone/Tablet/Auto, Android TV Leanback, Desktop & Big-Picture TV, Web Studio PWA & `site/tv/`, shared `:core/*`/`:source/*` modules, and `rust/sitara-core` (`449,388 B`). |
| Action pills | `docs/assets/brand/btn-{site,studio,quickstart,features}.svg` | Carbon Studio `#111114` and Ivory `#F5F5F7` pill navigation controls (`rx=19.25`, `40px` tall) for `README.md`. |
| Deterministic photography covers | `site/assets/covers/cover_{01..10}.jpg`, `desktop/src/main/resources/covers/`, `app/src/debug/assets/covers/` | `10` bespoke `512x512` editorial photographs (excluded cleanly from `app-release-unsigned.apk`). |

## Typography provenance

Bundled app and self-hosted web fonts (`app`, `site/assets/fonts/`) use static instances of the official **Inter 4.001** typeface (`inter_{regular,medium,semibold,bold}.ttf`, `inter_display_{bold,extrabold}.ttf`, project https://github.com/rsms/inter) under the SIL Open Font License (`OFL.txt`).

No competitor font, image, logo, or source file is shipped.
