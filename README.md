# S-Art

Fast image → ASCII art for Android. Pick a photo, choose the characters to draw with, and share
the result as text or as an image.

```
 .:-=+*#%@   ← you decide which characters are used
```

## Features

- **Any image in:** use the system photo picker, take a camera photo, or *Share → S-Art* from any
  app. No permissions are requested.
- **Your characters:** start from a preset (Classic, Detailed, Blocks `░▒▓█`, Dots, Binary) or type
  your own. Type them in any order: S-Art measures how much ink each glyph uses and sorts them light
  → dense automatically. Characters that can't sit on a monospace grid (emoji, CJK) are skipped and
  reported.
- **Live preview:** every change re-renders instantly. Pinch to zoom, drag to pan, double-tap to
  toggle zoom.
- **Width & invert:** 20–300 columns. Invert draws light characters on dark paper.
- **Export:** copy the text, share it as text or as a PNG, or save the PNG anywhere.
- Material 3 with dynamic colour and dark theme. Settings are remembered between launches.

## How it works

```
Uri ──ImageDecoder (≤1600 px, EXIF-aware)──▶ GrayImage (8-bit luma + optional alpha)
                                                │  once per image
            charset ─GlyphInkMeter─▶ CharRamp   │
                                         ▼      ▼
                        AsciiConverter.convert(image, columns, ramp, invert, cellAspect)
                                         │  ~4 ms for 1600×1200 → 300 columns (JVM)
                                         ▼
                 AsciiArt ──▶ preview (Canvas, zoomable) · text · PNG (same renderer)
```

- **Area averaging.** Each character cell is the mean of all pixels it covers, computed in a
  single pass over a byte array. This holds up at any scale and needs no buffers sized to the image.
- **Aspect correction.** Monospace cells are taller than wide (0.6 em × 1.32 em in the bundled
  font). The row count is corrected so the art keeps the photo's proportions.
- **Auto contrast.** Cell values are stretched from the 1st to the 99th percentile, so dull photos
  still use the whole character ramp.
- **Transparency** counts as background (blank) in both normal and inverted mode.
- **One font everywhere.** JetBrains Mono is bundled, with ligatures disabled. The preview, the PNG
  export and the glyph-density measurement all use it, so the result looks the same on every device.
  Its full-block glyph spans the whole line height, so block art tiles seamlessly.
- **Responsive.** Conversions run on `Dispatchers.Default` through `mapLatest`, and the converter
  checks for cancellation every row, so stale work is dropped while the slider moves.

### Modules

| Module  | Contents |
|---------|----------|
| `:core` | Pure Kotlin/JVM: `GrayImage`, `CharRamp`, `AsciiConverter`, `Presets`, with unit tests. No Android dependencies. |
| `:app`  | Android/Compose: `MainActivity`, `MainViewModel`, the UI (`ui/`), decoding and settings (`data/`), font and rendering (`render/`). |

## Build

Requirements: JDK 17+ and the Android SDK (platform 37, build-tools 37). Point `ANDROID_HOME` at
the SDK, or put `sdk.dir=/path/to/sdk` in `local.properties`.

```bash
./gradlew :core:test          # engine unit tests (JVM only, no SDK needed)
./gradlew assembleDebug       # app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug        # install on a connected device/emulator
```

Release builds are minified with R8 but unsigned. Add your own `signingConfig` to publish.

## Credits

- [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono): SIL Open Font License 1.1, see
  `app/src/main/assets/licenses/JetBrainsMono-OFL.txt`.
- [Material Symbols](https://github.com/google/material-design-icons): Apache License 2.0.
