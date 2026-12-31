# joinVID

English | [简体中文](README.zh-CN.md)

A simple, privacy-friendly, offline Android app for framing, trimming, color-adjusting, and joining videos into a single compact, YouTube-ready MP4.

[![Release](https://img.shields.io/github/v/release/dongyingwu/joinVID)](https://github.com/dongyingwu/joinVID/releases)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-34D399?logo=android&logoColor=white)](https://github.com/dongyingwu/joinVID/releases)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg)](LICENSE)

## Screenshots (English Interface)

| Main Editor (Dark) | Main Editor (Light) | Edit Clip (Trim / Adjust / Transition) | Export Options |
| :---: | :---: | :---: | :---: |
| ![joinVID Main Editor Dark](docs/screenshots/editor.jpg) | ![joinVID Main Editor Light](docs/screenshots/editor-light.jpg) | ![joinVID Edit Clip](docs/screenshots/edit-clip.jpg) | ![joinVID Export Dialog](docs/screenshots/export-dialog.jpg) |

*UI preview images illustrating the Dark and Light themes (matching SeeTone). The app includes built-in **Dark / Light** theme and **English / 中文** language toggles in the top bar.*

## Features

- **Flexible output framing:** Match **Video #1** automatically or pick a fixed frame — `720×720`, `1080×1080`, `720×1280`, `1280×720`, `1080×1920`, or `1920×1080`.
- **Interactive scale & pan:** Pinch to zoom, drag to reposition, double-tap to reset, or use the slider and **Fit / Fill / Center / Reset** shortcuts.
- **Per-clip editing:**
  - **Trim:** Drag filmstrip handles or fine-tune Start/End in `±0.1s / ±0.5s` steps.
  - **Adjust:** Live preview for **Brightness, Contrast, Tint (Green ↔ Magenta), and Saturation** with Original/Edited comparison.
  - **Transitions:** **Cut**, **Cross Dissolve**, **Fade**, **Fade White**, and **Wipe Left / Right / Up / Down** (`0.3s–1.2s`).
- **Audio matching & leveling:** Choose **Auto Even** (targets `-16 dBFS` with peak limiting), **Match #1**, or **Original**. Automatically resamples, mixes channels, pads silent clips, or strips audio when Video #1 has none.
- **Broad format support:** Accepts **MP4, WebM, MKV, MOV**, etc. including **H.264, H.265/HEVC, VP9, VP8, AV1, AAC, Opus, Vorbis, FLAC, MP3, AC-3/E-AC-3**.
- **Compact fast-start MP4 export:** Choose **Compact**, **YouTube**, or **High** quality and **H.264** or **H.265** codec, saved locally to `Movies/joinVID/`.
- **100% offline:** All processing runs on-device via AndroidX Media3 — no account, no cloud upload, no ads.

## Download

Grab the latest signed APK from [**GitHub Releases**](https://github.com/dongyingwu/joinVID/releases):

- `joinVID-v1.0.0-release.apk` — direct Android install
- `joinVID-v1.0.0-release.aab` — Google Play App Bundle
- `SHA256SUMS.txt` — SHA-256 verification checksums

## Workflow

1. **Load your first video** and choose an output frame (default: match Video #1).
2. **Scale and pan** each clip inside the preview frame using touch gestures or the quick buttons.
3. **Append more videos** and reorder or remove them from the top clip strip.
4. **Edit Clip** to trim, adjust color, or pick join transitions (or tap the transition badge directly between clips).
5. **Export** with your preferred filename, audio volume mode, quality preset, and codec.

## Technical Notes

- **Exact transform parity:** Compose preview and Media3 OpenGL export share the same normalized `(scale, panX, panY)` transform via `Presentation(LAYOUT_SCALE_TO_FIT)` + `MatrixTransformation` in NDC space.
- **Resilient decoding:** Automatically retries decoder failures across keyframe-aligned seeking, hardware-only selection with relaxed codec metadata (for clips with over-declared H.264 profile/level tags like `avc1.640033` on 1080p30), and software fallback.
- **Audio pipeline:** `ChannelMixingAudioProcessor` + `SonicAudioProcessor` + soft-limited `GainAudioProcessor` + fade envelopes.
- **Compact fast-start output:** `InAppMp4Muxer` with `setAttemptStreamableOutputEnabled(true)` and HDR → SDR OpenGL tone mapping.

## Build from Source

Requires JDK 17+ and Android SDK (`compileSdk 37.2`, `targetSdk 36`, `minSdk 24`).

```powershell
.\gradlew.bat assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## License & Name Policy

**joinVID** is open-source software licensed under the **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** — see [LICENSE](LICENSE). Any modified or derivative version must also be released as open source under GPLv3.

- **No Warranty / No Liability:** Provided **"as is"** without warranty of any kind, and copyright holders are not liable for any damages arising from its use (see GPLv3 Sections 15 and 16).
- **Name & Branding Policy:** Pursuant to **GPLv3 Section 7(e)**, this license does **not** grant trademark or branding rights. Forks and modified distributions must use a different app name, icon/logo, and Android `applicationId` — see [TRADEMARK.md](TRADEMARK.md) and [NOTICE](NOTICE).
