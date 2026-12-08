# S-Art

Fast photo → ASCII art for Android. Pick a photo, choose the characters to draw with, and share
the result as text or as an image, or save it to your gallery.

![Real photos converted by the S-Art engine](docs/images/photo-results.jpg)

*Real photos converted at 100 columns by the S-Art engine and rendered the way the app exports
them (generated on the JVM; see [photo verification](#photo-verification)).*

## Features

- **Any image in:** use the system photo picker, take a camera photo, or *Share → S-Art* from any
  app. No permissions are requested.
- **Your characters:** start from a preset (Classic, Detailed, Blocks `░▒▓█`, Dots, Binary) or type
  your own. Type them in any order: S-Art measures how much ink each glyph uses and sorts them light
  → dense automatically. Characters that can't sit on a monospace grid (emoji, CJK) are skipped and
  reported.
- **Live preview:** every change re-renders instantly. Pinch to zoom, drag to pan, double-tap to
  toggle zoom.
- **Made for photos:** outlines are sharpened, tones are matched to each character's real ink,
  and sets with few characters (Blocks, Dots, Binary) are dithered automatically. Phone photos
  (HEIC, EXIF rotation, wide-gamut/HDR, very large files) are decoded straight to a small sRGB copy.
- **Colour:** one toggle tints every character, and the paper behind it, with the photo's colours.
- **Width & invert:** 20–300 columns (more columns, more facial detail). Invert draws light
  characters on dark paper, best for night shots.
- **Export:** copy the text, share it as text or as a PNG, or save the PNG to Photos
  (`Pictures/S-Art`, Android 10+; Android 9 asks where to save).
- Material 3 with dynamic colour and dark theme. Settings are remembered between launches.

## How it works

```
Uri ──ImageDecoder (≤1600 px, sRGB, EXIF-aware)──▶ SourceImage (ARGB + 8-bit luma)
                                                      │  once per photo
     charset ─GlyphInkMeter─▶ CharRamp (chars + tones) │
                                         ▼            ▼
   AsciiConverter.convert: area average → contrast stretch → sharpen → nearest tone / dither
                                         │  ~10 ms for 1600×1200 → 300 columns, all features (JVM)
                                         ▼
       AsciiArt (+ cell colours) ──▶ preview (Canvas, zoomable) · text · PNG (same renderer)
```

- **Area averaging.** Each character cell is the mean of all pixels it covers, computed in a
  single pass over a byte array. This holds up at any scale and needs no buffers sized to the image.
- **Aspect correction.** Monospace cells are taller than wide (0.6 em × 1.32 em in the bundled
  font). The row count is corrected so the art keeps the photo's proportions.
- **Auto contrast.** Cell values are stretched from the 1st to the 99th percentile, so dull photos
  still use the whole character ramp.
- **Sharpening.** An unsharp mask on the character grid (strength 0.75) restores the outlines that
  vanish when hundreds of pixels collapse into one character.
- **True tones.** Each character's tone is its measured ink, so a 70% grey gets a character with
  about 70% of the densest character's ink, not just "the 7th of 10".
- **Dithering.** Sets of six characters or fewer use serpentine Floyd–Steinberg error diffusion
  over their real tones, which turns flat bands into smooth gradients.
- **Colour.** Each cell's average colour inks its character, and the cell's paper moves 35% toward
  that colour. Rendering is one `drawText` per row plus two nearest-neighbour bitmap draws (one
  pixel per cell, glyphs coloured with `SRC_IN`), never one draw per character.
- **Transparency** counts as background (blank) in both normal and inverted mode.
- **One font everywhere.** JetBrains Mono is bundled, with ligatures disabled. The preview, the PNG
  export and the glyph-density measurement all use it, so the result looks the same on every device.
  Exported PNGs put every cell on whole pixels (exact line height, plus a horizontal text scale of
  a few percent), so block art tiles without hairline seams.
- **Responsive.** Conversions run on `Dispatchers.Default` through `mapLatest`, and the converter
  checks for cancellation every row, so stale work is dropped while the slider moves.

### Modules

| Module  | Contents |
|---------|----------|
| `:core` | Pure Kotlin/JVM: `SourceImage`, `CharRamp`, `AsciiConverter`, `Presets`, with unit tests and real-photo regression tests. No Android dependencies. |
| `:app`  | Android/Compose: `MainActivity`, `MainViewModel`, the UI (`ui/`), decoding and settings (`data/`), font and rendering (`render/`). |

## Photo verification

The photo pipeline was tuned on real photographs (a portrait, a cat, food and a night scene), not
synthetic shapes. Every choice was checked side by side, and tone fidelity was measured: the
correlation between each character's real ink and the photo's darkness per cell, lightly blurred
the way the eye blends neighbouring characters.

| Choice | Evidence |
|---|---|
| Characters picked by measured ink, not by rank | Tone error (1 − r), averaged over 5 photos at 100 columns: Classic 0.026 → 0.010, Detailed 0.024 → 0.002. |
| Dithering only for ≤ 6 characters | With measured tones plus dithering: Blocks 0.020 → 0.005, Dots 0.205 → 0.037. On Classic/Detailed it adds visible noise for no gain. |
| Sharpen 0.75 | Restores hair, shoulder and cup outlines; 1.0 starts to look gritty in fur. |
| 35% colour wash behind characters | Coloured characters alone looked dim (strokes cover 10–30% of a cell); with the wash, faces and objects are recognisable at a glance. |

`core/src/test/kotlin/app/sart/core/PhotoConversionTest.kt` keeps this from regressing: it
converts two real CC0 photos and checks tone fidelity, dithering gains, character usage and
colour accuracy.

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

- Sample photos (README image and tests): `chelsea` and `coffee` (CC0) and `rocket` (public domain,
  SpaceX), from the scikit-image sample data.
- [JetBrains Mono](https://github.com/JetBrains/JetBrainsMono): SIL Open Font License 1.1, see
  `app/src/main/assets/licenses/JetBrainsMono-OFL.txt`.
- [Material Symbols](https://github.com/google/material-design-icons): Apache License 2.0.
