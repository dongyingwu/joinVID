# joinVID

Simple Android app for framing, editing, and joining videos (MP4, WebM, MKV, and more) into a single compact, YouTube-ready MP4.

## Workflow

1. **Load the first video** — supports **MP4, WebM, MKV, MOV**, etc. with codecs including **H.264, H.265/HEVC, VP9, VP8, AV1, AAC, Opus, Vorbis, FLAC, MP3, AC-3/E-AC-3**.
2. **Choose output frame** — pick **First video** (default, matches Video #1), **720×720**, **1080×1080**, **720×1280**, **1280×720**, **1080×1920**, or **1920×1080** directly on the start screen or from the top bar **Frame** pill. FPS and audio format follow the first video.
3. **Scale and pan the first video** — pinch to scale, drag to pan, double-tap to reset, or use the Scale slider and **Fit / Fill / Center / Reset** buttons inside the live preview frame.
4. **Add more videos** — tap **Add** to load the next clip (MP4, WebM, MKV, etc.) and scale/pan it independently inside the same frame.
5. **Edit** — tap **Edit** next to **Join** to open the edit screen for the current video:
   - **Trim**: drag the filmstrip handles or use `±0.1s / ±0.5s` buttons to set Start and End.
   - **Adjust**: tune **Brightness, Contrast, Tint (Green ↔ Magenta), and Saturation** with a live preview and Original/Edited toggle.
   - **Transition**: pick the transition between each join (**Cut** by default, plus **Cross Dissolve, Fade, Fade White, Wipe Left/Right/Up/Down**) and duration (`0.3s–1.2s`). You can also tap the transition badge between clips on the main strip.
6. **Join** — tap **Join**, pick filename / audio leveling / quality preset (**Compact**, **YouTube**, **High**) / codec (**H.264** or **H.265**), and export to `Movies/joinVID/`.

## Technical Notes

- **Exact transform parity**: the preview and Media3 export share the same normalized `(scale, panX, panY)` transform applied via `Presentation(LAYOUT_SCALE_TO_FIT)` + `MatrixTransformation` in NDC space.
- **Audio matching & leveling**:
  - Three selectable modes in the **Join** dialog: **Auto Even** (default, normalizes clips toward `-16 dBFS` RMS with peak limiting), **Match #1** (adjusts all other clips to match Video `#1`'s loudness), and **Original** (leaves loudness unchanged).
  - Resamples via `SonicAudioProcessor`, mixes channels via `ChannelMixingAudioProcessor`, applies soft-limited per-clip gain via `GainAudioProcessor`, inserts silence for clips without audio when video `#1` has audio, or strips audio when video `#1` is silent.
- **Compact fast-start output**: uses `InAppMp4Muxer` with `setAttemptStreamableOutputEnabled(true)` and HDR → SDR OpenGL tone mapping.

## Build

Requires JDK 17+ and Android SDK (compileSdk 37.2, targetSdk 36, minSdk 24).

```powershell
.\gradlew.bat assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.

## License & Name Policy

**joinVID** is open-source software licensed under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)** — see [LICENSE](LICENSE). Any modified or derivative version must also be released as open source under GPLv3.

Pursuant to **GPLv3 Section 7(e)**, this license does **not** grant trademark or branding rights. Forks and modified distributions **must use a different app name, icon/logo, and Android `applicationId`** — see [TRADEMARK.md](TRADEMARK.md) and [NOTICE](NOTICE).
