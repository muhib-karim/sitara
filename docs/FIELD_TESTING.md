# Physical-Device Field Testing Protocol

Sitara's cloud CI verifies unit tests (`1,474+` Kotlin `@Test`s, `14` iOS XCTests, `43+` Python tool tests), `204` Roborazzi visual baselines, `80/80` cross-surface UX agent journeys, API 34 emulator performance/AutoMix gates, and live native desktop playback (`mpv` / `ffmpeg` `--null-audio`).

Use `tools/field_test.py` and the checklist below for physical hardware sign-off before promoting a release to store channels.

## Automated Commands

```sh
# 1. Verify APK signature + F-Droid reproducibility (no 0x504b4453 DependencyInfoBlock)
python3 tools/field_test.py apk-audit sitara-v8.1.0.apk --require-signed

# 2. Verify live Desktop native audio (mpv JSON-IPC or ffmpeg + lavfi DSP)
python3 tools/field_test.py desktop --binary /path/to/mpv --soak-sec 1.0 --report artifacts/desktop-field.json

# 3. Physical Android phone/tablet/TV over USB or wireless ADB
python3 tools/field_test.py android --cold-runs 5 --report artifacts/android-field.json

# 4. Enumerate paired physical iPhones/iPads on macOS
python3 tools/field_test.py ios --report artifacts/ios-field.json
```

## Hardware Sign-Off Matrix

| Area | Check | Pass Criteria |
| --- | --- | --- |
| **USB DAC / Wired** | Plug USB-C/Lightning DAC, open Signal Path | Sample rate matches DAC output; Pure Direct eliminates audible EQ coloration |
| **Bluetooth (LDAC/AAC)** | Pair headphones, toggle AutoEQ & crossfeed | Clean disconnect pause; zero glitching on codec switch |
| **Background Audio** | Lock screen 15+ min with screen off | Playback continues uninterrupted; lock-screen scrubber & skip stay synced |
| **Auto / CarPlay** | Connect head unit & test voice/browse | Queue jump, play/pause, and dark/light legibility work cleanly |
| **Battery & Thermal** | 30-min ambient shader + lyrics playback | No excessive drain or sustained throttling |
| **Desktop Soak** | Play 20 min with EQ/AutoEQ/SponsorBlock | Zero `mpv`/`ffmpeg` zombie processes on exit; live spectrum stays responsive |
