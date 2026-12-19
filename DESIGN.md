---
version: alpha
name: Sitara Carbon Studio & Archival Gallery Paper (v8.0.0)
description: >-
  Unified eight-surface design system for Sitara across Native iOS & iPadOS, Android Phone/Tablet/Auto,
  Android TV Leanback, Desktop (macOS/Windows/Linux + Big-Picture TV), Homepage, Web Studio PWA, and Smart TV Web.
---

## Overview

Sitara is an open-source (GNU GPL-3.0), eight-surface acoustic music studio built around one material world: **Carbon Studio** darkroom hardware and **Archival Gallery Paper**. The GitHub Pages homepage workbench defines the exact visual standard for every player surface: calm neutral frames, squared-soft editorial sleeves, borderless monospace signal-path telemetry, hairline-separated controls, Starlight Gold focus and lyric highlights, and Pure Direct Emerald bit-transparency feedback.

- **Brand Character:** Exact, unhurried, architectural, quiet.
- **Material World:** Matte obsidian anodized audio hardware (`#08080A` / `#111114`) paired with archival museum paper (`#F6F5F2` / `#FFFFFF`) and `1 px` hairlines. Zero neon purple/indigo glow blobs, zero nested card clutter, zero loud uppercase label shouting, zero gradient text (`bg-clip-text`) on headings or chrome.
- **Signature Detail:** Inline monospace Signal Path readout (`● 48 kHz · 32-BIT · DSP`) shifting smoothly from Starlight Gold (`#F5B841`) to Emerald (`#22C58B` / `#2DD4BF`) on Pure Direct bypass, paired with a `2 px` vertical active lyric accent rail.
- **Live Component & Design References Checked:**
  - `https://shaders.paper.design/` (Paper Shaders): ultra-restrained film grain + subtle static/low-power shader washes (`opacity <= 0.16` in light, dark-room vignette ceiling in dark) that never obscure typography.
  - `https://transitions.dev/` & `https://bencho.dev/`: tactile cover-stage reveal, hairline scrubbers, `scale(0.97)` press response, and crisp `cubic-bezier(0.23, 1, 0.32, 1)` UI deceleration with zero animation on high-frequency Cmd/Ctrl+K actions.
  - `docs/design/REFERENCES.md`: BitChord (static artwork wash + glass grouping), Metrolist (lyrics focus + transport reachability), and Meld (quiet content density).

## Colors

Three neutral surfaces + high-contrast ivory/obsidian primary controls + two strictly functional status accents (`<= 10%` of viewport area).

```yaml
colors:
  primary: "#F5F5F7"
  on-primary: "#08080A"
  accent-gold: "#F5B841"
  accent-pure: "#22C58B"
  dark:
    canvas: "#08080A"
    surface: "#111114"
    elevated: "#18181C"
    dock: "#0E0E12"
    text-primary: "#F5F5F7"
    text-secondary: "#9A9AA3"
    text-muted: "#71717A"
    hairline: "rgba(255, 255, 255, 0.08)"
    accent: "#F5B841"
    pure: "#22C58B"
  light:
    canvas: "#F6F5F2"
    surface: "#FFFFFF"
    elevated: "#ECEAE4"
    dock: "#FFFFFF"
    text-primary: "#111113"
    text-secondary: "#5A5C66"
    text-muted: "#6E707A"
    hairline: "rgba(17, 17, 19, 0.09)"
    accent: "#874B00"
    pure: "#15803D"
  oled:
    canvas: "#000000"
    surface: "#070709"
    elevated: "#111114"
    dock: "#08080A"
```

## Typography

Self-hosted `InterDisplay` + `Inter` (OFL) with platform system monospace (`tabular-nums`) exclusively for sample rates, dB readouts, frequencies, BPM/Camelot keys, and clocks. Sentence case everywhere across UI labels and headings.

```yaml
typography:
  display-hero:
    fontFamily: InterDisplay
    fontSize: 56px
    fontWeight: 800
    lineHeight: 1.0
    letterSpacing: -0.035em
  lyric-active:
    fontFamily: InterDisplay
    fontSize: 28px
    fontWeight: 800
    lineHeight: 1.24
    letterSpacing: -0.02em
  title-stage:
    fontFamily: InterDisplay
    fontSize: 24px
    fontWeight: 800
    lineHeight: 1.15
    letterSpacing: -0.02em
  section-heading:
    fontFamily: InterDisplay
    fontSize: 20px
    fontWeight: 700
    lineHeight: 1.2
    letterSpacing: -0.015em
  row-title:
    fontFamily: Inter
    fontSize: 15px
    fontWeight: 600
    lineHeight: 1.35
  body-md:
    fontFamily: Inter
    fontSize: 15px
    fontWeight: 400
    lineHeight: 1.5
  meta-sm:
    fontFamily: Inter
    fontSize: 13px
    fontWeight: 500
    lineHeight: 1.35
  telemetry-mono:
    fontFamily: ui-monospace
    fontSize: 12px
    fontWeight: 600
    lineHeight: 1.2
```

## Layout

Fluid museum workbench cadence built on a strict `4 px` grid: sidebar navigation (`236–260 px` on regular widths), primary listening workbench divided internally by `1 px` hairlines instead of nested bordered boxes, persistent bottom transport dock (`>= 96 px` scroll bottom inset), and 5% overscan-safe margins (`>= 48 px` bottom clearance) on 10-foot TV surfaces.

```yaml
spacing:
  base: 4px
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  xl: 32px
  gutter: 20px
  section-gap: 28px
  tv-overscan-x: 64px
  tv-overscan-y: 48px
```

## Elevation & Depth

Depth relies on stepped neutral luminance (`canvas -> surface -> elevated`), `1 px` hairlines (`8–9%` opacity), and subtle optical glass backdrop blur (`24–36 px`) strictly on floating docks, popovers, and artwork backings — never muddy Material drop shadows.

## Shapes

Quiet geometric discipline: squared-soft album sleeves (`10–16 px` on shelves/stages), architectural panels (`18–22 px`), hairline controls (`10–12 px`), and pill capsules reserved strictly for primary transport play discs, segmented toggles, and primary CTA pills.

```yaml
rounded:
  sm: 8px
  md: 12px
  lg: 16px
  xl: 22px
  full: 999px
```

## Motion & Micro-interaction

Purpose-driven hardware timing (`100–240 ms` UI transitions, zero animation on high-frequency Cmd/Ctrl+K shortcuts, `40–80 ms` staggered section reveals, continuous subtle shader paused immediately when `hidden`, `idle`, `uitest`, or `prefers-reduced-motion` is active).

```yaml
motion:
  press-feedback:
    duration: 150ms
    delay: 0ms
    timingFunction: cubic-bezier(0.23, 1, 0.32, 1)
  drawer-slide:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.32, 0.72, 0, 1)
  hero-stagger:
    duration: 280ms
    delay: 50ms
    timingFunction: cubic-bezier(0.22, 1, 0.36, 1)
```

## Voice & Content Strategy

- **Tone:** Direct, calm, technically honest (never claim YouTube AAC/Opus streams are lossless; never invent benchmarks).
- **Capitalization:** Sentence case across navigation, section heads, settings toggles, and action pills (`Featured session`, `Studio tools`, `Pure Direct`, `Signal Path`).
- **Telemetry Formatting:** Use `tabular-nums` monospace with middle dots (`·`) and unit spacing (`48 kHz`, `±12.0 dB`, `-14.0 LUFS`, `1.82 µs`).

## Components

Every player surface implements the exact component contract shared with the Homepage workbench:

- **Listening Workbench Stage:** Squared-soft cover sleeve (`160–268 px` scaled cleanly per viewport), title + `artist · album`, inline borderless monospace Signal Path pill (`● 48 kHz · 32-BIT · DSP`), `3–6 px` hairline scrubber expanding on hover/drag with SponsorBlock segment ticks and A–B loop band, transport cluster (shuffle / prev / high-contrast play disc / next / repeat), and hairline-separated live lyrics rail.
- **Kinetic Lyrics Rail:** Left-aligned `InterDisplay` (right-aligned for RTL scripts), `2 px` Starlight Gold active indicator bar, crisp active line contrast (`>= 7:1`), non-blocking offline transliteration sub-line, zero blur on scrolling lines.
- **Hardware EQ Console:** Logarithmic `31 Hz – 16 kHz` combined curve canvas with Starlight Gold spline (Emerald flat unity line in Pure Direct), aligned `10`-band vertical faders with `0 dB` center hairline, and AutoEQ headphone target selector.
- **Switch & Toggle Rows:** Explicit `HStack` row label + `.labelsHidden()` native switch thumb (`>= 44×44 pt` accessible hit box) so touch, screen readers, and automated UI agents actuate the switch directly.

## Do's and Don'ts

- **Do** pause ambient GPU shaders / Metal `TimelineView` / WebGL2 loops whenever `document.hidden`, idle, reduced-motion, or UI test mode is active.
- **Do** verify every interactive element meets `44×44 pt` (iOS) / `48×48 dp` (Android) / `38 px` (Web) touch bounds and `>= 4.5:1` WCAG AA text contrast.
- **Don't** stack bordered card boxes inside bordered panels where a `1 px` hairline divider works cleanly.
- **Don't** use gradient text, pulsing decorative dots on static headings, or uppercase tracked micro-labels.
