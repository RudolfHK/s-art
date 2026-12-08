<div align="center">

<img src="docs/images/logo.png" width="96" height="96" alt="S-Art app icon">

# S-Art

**Turn any photo into ASCII art on your phone, in milliseconds.**<br>
Pick a picture, choose the characters to draw with, then share the result as text or as an image.

![Android 9+](https://img.shields.io/badge/Android-9%2B%20(API%2028)-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.5-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![Status](https://img.shields.io/badge/status-pre--release-F9A825)

<img src="docs/images/hero.jpg" alt="A photo of an espresso cup next to the same photo as black-and-white ASCII art and as colour ASCII art" width="100%">

<sub>Real output of the S-Art engine: the Classic preset at 72 columns, plain and in colour.</sub>

[Features](#features) · [Showcase](#showcase) · [How to use](#how-to-use) · [Set up](#set-up) · [How it works](#how-it-works) · [Status](#project-status) · [Credits](#credits)

</div>

## What it is

S-Art is a small Android app that converts images into ASCII art. You choose the characters it
draws with, from a preset or typed yourself, and every change shows up in the preview straight away.
It is built for real phone photos, so faces, pets and food stay recognisable, not only logos and
line drawings.

## Features

- 📷 **Any image in.** Use the photo picker or the camera, or choose *Share → S-Art* in any other
  app. S-Art asks for no permissions.
- 🔤 **Your characters.** Start from one of five presets or type your own, in any order. S-Art
  measures how much ink each character uses and sorts them from light to dense for you.
- ⚡ **Instant preview.** The art redraws while you drag the slider. Pinch to zoom, drag to pan and
  double-tap to toggle zoom.
- 🖼️ **Made for photos.** Edges are sharpened, each tone gets the character with the matching ink,
  and small character sets are dithered automatically. HEIC, rotated, HDR and very large photos are
  all handled.
- 🎨 **Colour and invert.** Tint every character with the photo's colours, or draw light
  characters on dark paper.
- 🔍 **Up to 1000 characters across.** Drag **Detail** from bold, chunky art (20 columns) to
  photographic detail (1000). Zoom in to read every character.
- 📤 **Export.** Copy the text, share it as text or as a PNG, or save the PNG to Photos
  (`Pictures/S-Art`; Android 9 asks where to save). Pick the image size, up to 64 megapixels, so
  even the most detailed art keeps readable characters.
- 🌗 **Lean.** One screen with Material 3, dynamic colour and dark theme. It remembers your
  settings between launches.

## Showcase

> [!NOTE]
> Every picture below is real output of the S-Art engine (`:core`), drawn with the app's font and
> colour rules. The images were rendered on a computer, not screenshots from a phone. See
> [Project status](#project-status).

### Five presets, one tap each

<img src="docs/images/presets.jpg" alt="An espresso photo converted with the Classic, Detailed, Blocks, Dots and Binary presets" width="100%">

| Preset | Characters | Best for |
|---|---|---|
| **Classic** | `␣.:-=+*#%@` | The classic ASCII look, and the default |
| **Detailed** | 70 characters: `` ␣.'`^",:;Il!i … 8%B@$ `` | Maximum tonal detail at high widths |
| **Blocks** | `␣░▒▓█` | Bold, smooth shading (dithered automatically) |
| **Dots** | `␣·•●` | A halftone, newspaper look |
| **Binary** | `01` | Matrix-style posters |

<sub>␣ is a space, the lightest tone. Sets of six characters or fewer are dithered automatically.</sub>

### Normal, invert, colour

<img src="docs/images/modes.jpg" alt="A cat photo in Blocks: normal, inverted, in colour, and inverted in colour" width="100%">

**Invert** draws light characters on dark paper and keeps the picture the right way round. It
suits night shots and dark mode. **Colour** inks each character with the photo's colour there and
tints the paper behind it. *(Blocks preset, 80 columns.)*

### Detail: from bold to photographic

<img src="docs/images/detail.jpg" alt="An eagle photo next to its ASCII art at 60 columns and at 1000 columns" width="100%">

The **Detail** slider sets how many characters fit across, from 20 to 1000. Few characters give
bold, graphic art you can read as text. Many characters reproduce the photo itself: from a
distance, 1000 columns look like a pencil drawing. Zoom in and every feather is made of
characters:

<img src="docs/images/zoom.jpg" alt="Close-up of the 1000-column art: the eagle's head drawn with characters" width="100%">

The slider is logarithmic, so the low end, where every column counts, stays precise. Pinch or
double-tap to zoom until the characters are readable, at any detail. While they are too small
to make out, the preview shows the art as it looks from a distance, which keeps it smooth with
hundreds of thousands of characters.

#### Image size

Detailed art needs a large image to stay readable. The size button in the bottom bar shows the
exact pixel size for the current art and lets you choose:

| Size | Up to | Characters stay readable to about |
|---|---|---|
| **Standard** | 4096 px per side, 8 megapixels | 300 columns |
| **Large** | 8192 px per side, 24 megapixels | 600 columns |
| **Maximum** | 16384 px per side, 64 megapixels | 1000 columns |

Images are drawn and compressed in strips, so even the largest needs only a few megabytes of
memory.

### Your own characters

<img src="docs/images/custom.jpg" alt="The cat drawn with quadrant blocks, with circles, and with bar characters" width="100%">

Type any characters, in any order. S-Art measures the ink of each one in the bundled font and
sorts them, so `@ .` works just as well as ` .@`. The panels above were typed as `█▙▚▖ `,
`●◉◎○ ` and `█▇▆▅▄▃▂▁ ` (inverted). Characters that can't sit on a monospace grid, such as emoji
and CJK, are skipped and listed under the field.

### …or just text

**Copy text** gives you plain characters you can paste into a chat, a code comment or a README,
like this espresso at 64 columns. Art longer than about 100,000 characters is too big for the
clipboard, so *Share as text* sends it as a `.txt` file instead.

```text
@@@@@@@%%@@@@@%%#******#%%%##***######***************++++===::-:
@@@@@@@@@@@%#*******###=             :*##*********++++***+=====:
@@@@@@@%%#********##+   :===:::::---.   -***************+++=+=::
@@@@%#********###**   +++========::-.---  :=:=*++**********+++=:
@%#*******#######%*  ++=+**######**+=::-:   :***********+++==::=
*+****####**######*  **#%%##*******##*+=:. -#*+*****+*****+=::::
#*####**+*########%= .##*+=========:=***=  %%##++*****+++==++++:
###******#########%%#.  :=============:  -%%####*=++*++++*+*****
++++***+########**##%%@*-     ...     :*%%@#######**************
*++*++==%*####**######%%@@@%%##**#%@@@%#**#########*******#*****
=++++++*%:######%%%@@@@%@@@@@@@@@@%###@@#%#########****#*###*###
*****+**@#:###%%%%@@@@%*:#%@@@@@@@%####@@@%#########**####******
*+=+***+@@*#%%%%%%@@@###%@@@@@@@@@@== *##%@######*%#*######*****
*+++++==#@@#*#%%%%%@@@%%@%%@@@@@@@@=*=+#%@%######%%#####********
++++=+=::#@@@#*#%%%%@@@@@@@@@@@@@@@@##@@%%###*#%@%#######**###**
+==:=:==:.*@@@@#***#%%@@@@@@@@@@@@@@@@@%###*#@@@%###***#*##*****
+=::==--::::#@@@@@@###%@%%%%%%%%%%##***##%@@@@%%###*************
===:-...---   +#@@@@@@@@@%%%%###%%%@@@@@@@@@%%#************#**##
```

## How to use

1. **Bring a picture.** Tap **Choose image** or **Take photo**, or share an image to S-Art from
   your gallery, browser or chat app.
2. **Pick the characters.** Tap a preset chip, or type your own characters in the field.
   S-Art shows the order it uses (light → dense).
3. **Tune and export.** Drag **Detail**, toggle **Colour** or **Invert**, then **Copy text**,
   **Share** (as text or image) or **Save to Photos**. The size button next to them sets how
   large the image is.

<details>
<summary><b>Screen layout</b> (a sketch, not a screenshot)</summary>

```text
┌──────────────────────────────────────┐
│ S-Art               [Choose] [Photo] │  image input
├──────────────────────────────────────┤
│                                      │
│                                      │
│            live preview              │  pinch · drag · double-tap
│                                      │
│                                      │
├──────────────────────────────────────┤
│ (Classic) (Detailed) (Blocks) (Dots) │  presets, scroll for Binary
│ ┌ Characters ──────────────────────┐ │
│ │  .:-=+*#%@                     x │ │  type your own
│ └──────────────────────────────────┘ │
│ Light → dense:  .:-=+*#%@            │
│ ───────o──────────── 100 × 45 [C][I] │  Detail · Colour · Invert
├──────────────────────────────────────┤
│ [Copy] [Share] [Save]  1,448 × 1,443 │  image size (px) menu
└──────────────────────────────────────┘
```

On tablets and in landscape the controls move into a side panel next to the preview.
</details>

## Set up

### Requirements

- **Device:** Android 9 (API 28) or newer: a phone, a tablet or an emulator.
- **To build:** [Android Studio](https://developer.android.com/studio) with Android SDK platform 37,
  **or** JDK 17+ and the Android SDK command-line tools.
- **Gradle:** comes with the repo (`./gradlew`), so there is nothing to install.

### Android Studio

1. **File → Open** and select the cloned `s-art` folder.
2. Let Gradle sync. If Studio asks for SDK platform 37, install it.
3. Select the **app** run configuration and a device, then press **Run ▶**.

### Command line

```bash
git clone https://github.com/RudolfHK/s-art.git
cd s-art

# Tell Gradle where the Android SDK is (or export ANDROID_HOME instead)
echo "sdk.dir=$HOME/Android/Sdk" > local.properties

./gradlew assembleDebug    # → app/build/outputs/apk/debug/app-debug.apk
./gradlew installDebug     # install on a connected device or running emulator
```

Release builds (`./gradlew assembleRelease`) are minified with R8 but unsigned. Add your own
`signingConfig` before you publish.

### Run the tests

```bash
./gradlew :core:test       # 65 engine tests, needs only a JDK (no Android SDK)
```

They include regression tests on real photos (tone fidelity, dithering, character usage, colour
accuracy), the detail scale, export sizing, the PNG encoder and a 1000-column conversion.

### Troubleshooting

<details>
<summary><code>SDK location not found</code></summary>

Create `local.properties` with `sdk.dir=/path/to/Android/Sdk`, or set `ANDROID_HOME`. Android Studio
does this for you when it opens the project.
</details>

<details>
<summary><code>Failed to find target with hash string 'android-37'</code> or a licence error</summary>

Install the platform and accept the licences:
`sdkmanager "platforms;android-37"` and then `sdkmanager --licenses`.
</details>

<details>
<summary><code>Unsupported class file major version</code> or a Gradle JDK error</summary>

Gradle needs JDK 17 or newer. In Android Studio, open **Settings → Build Tools → Gradle → Gradle
JDK**. On the command line, point `JAVA_HOME` at JDK 17+.
</details>

## How it works

```text
Uri ──ImageDecoder (≤2560 px, sRGB, EXIF-aware)──▶ SourceImage (ARGB + 8-bit luma)
                                                      │  once per photo
     charset ─GlyphInkMeter─▶ CharRamp (chars + tones) │
                                         ▼            ▼
   AsciiConverter.convert: area average → contrast stretch → sharpen → nearest tone / dither
                                         │  ~35 ms for 2560×1920 → 1000 columns (desktop JVM)
                                         ▼
       AsciiArt (+ cell colours) ──▶ preview (zoomable) · text · PNG (same renderer, in strips)
```

<details>
<summary><b>The pipeline, step by step</b></summary>

- **Decoding.** `ImageDecoder` reads HEIF/AVIF, Ultra HDR and wide-gamut photos and applies EXIF
  rotation. It decodes straight to a software sRGB bitmap of at most 2560 px: even at 1000
  columns every character averages several real pixels, and a 50-megapixel photo is never held at
  full size.
- **Area averaging.** Each cell is the mean of every pixel it covers, computed in a single pass
  over a byte array.
- **Aspect correction.** Monospace cells are taller than wide (0.6 em × 1.32 em in the bundled
  font), so the row count is corrected to keep the photo's proportions.
- **Auto contrast.** Cell values are stretched from the 1st to the 99th percentile, so even dull
  photos use the whole character set.
- **Sharpening.** An unsharp mask on the character grid (strength 0.75) brings back the outlines
  that vanish when hundreds of pixels become one character.
- **True tones.** Each character's tone is its measured ink. A 70% grey gets a character with
  about 70% of the densest character's ink, not just "the 7th of 10".
- **Dithering.** Sets of six characters or fewer use serpentine Floyd–Steinberg error diffusion,
  which turns flat bands into smooth gradients.
- **Colour.** Each character is inked with its cell's average colour, and the paper behind it moves
  35% toward that colour, using two nearest-neighbour bitmap draws with one pixel per cell. Text
  is drawn in runs of 32 characters, never character by character.
- **Preview at any detail.** Only the characters on screen are drawn, in runs that start at fixed
  columns, so the system's text layout cache keeps hitting while you pan. When characters would
  be smaller than 3 px, the preview shows an overview instead: one pixel per cell, mixing paper
  and ink by each character's measured ink, which is what the art looks like from a distance.
- **Export in strips.** The image is drawn a few megapixels at a time and streamed to a PNG
  encoder (`PngWriter`, with per-row filters), so a 64-megapixel image needs about 16 MB.
- **One font everywhere.** JetBrains Mono is bundled, with ligatures off. The preview, the PNG
  export and the ink measurement all use it, so the art looks the same on every device. Exported
  PNGs put every cell on whole pixels, so block art tiles without hairline seams.
- **Responsive.** Conversions run on `Dispatchers.Default` through `mapLatest`, and the converter
  checks for cancellation every row, so out-of-date work stops while the slider moves.
</details>

### Project structure

```text
s-art/
├── core/                    Pure Kotlin/JVM engine, no Android dependencies
│   └── src/main/kotlin/app/sart/core/
│       ├── SourceImage.kt      pixels + luma
│       ├── CharRamp.kt         characters sorted by measured ink
│       ├── AsciiConverter.kt   the conversion pipeline
│       ├── Detail.kt           the logarithmic detail scale
│       ├── ArtOverview.kt      the art seen from a distance
│       ├── ImageSize.kt        export sizes and pixel layout
│       ├── PngWriter.kt        streaming PNG encoder
│       └── Presets.kt          Classic, Detailed, Blocks, Dots, Binary
├── app/                     Android app (Jetpack Compose)
│   └── src/main/kotlin/app/sart/
│       ├── MainActivity.kt     entry point, Share → S-Art
│       ├── ui/                 screen, preview, ViewModel, theme
│       ├── data/               image decoding, saved settings
│       └── render/             font metrics, ink meter, renderer
└── docs/                    spec and README images
```

### Tech stack

| Area | Choice |
|---|---|
| Language | Kotlin 2.5, coroutines and `StateFlow` |
| UI | Jetpack Compose with Material 3, single activity, MVVM |
| Build | Gradle 9.9 (wrapper), Android Gradle Plugin 9.5, version catalog |
| Android | minSdk 28, target and compile SDK 37, R8 for release |
| Engine | Plain Kotlin/JVM, tested with `kotlin.test` and JUnit Platform |

<details>
<summary><b>Photo verification</b>: how the defaults were chosen</summary>

<br>

<img src="docs/images/photo-results.jpg" alt="Cat, espresso and rocket photos converted with Classic, Blocks and Detailed in colour, with conversion times" width="100%">

The photo pipeline was tuned on real photographs (a portrait, a cat, food and a night scene), not
synthetic shapes. Every choice was compared side by side and measured for **tone fidelity**: the
correlation between each character's real ink and the photo's darkness in that cell, lightly
blurred the way the eye blends neighbouring characters.

| Choice | Evidence |
|---|---|
| Characters picked by measured ink, not by rank | Tone error (1 − r), averaged over 5 photos at 100 columns: Classic 0.026 → 0.010, Detailed 0.024 → 0.002 |
| Dithering only for ≤ 6 characters | Measured tones plus dithering: Blocks 0.020 → 0.005, Dots 0.205 → 0.037. On Classic and Detailed it only adds noise. |
| Sharpen 0.75 | Brings back hair, shoulder and cup outlines; 1.0 starts to look gritty in fur |
| 35% colour wash behind the characters | Coloured characters alone looked dim (their strokes cover 10–30% of a cell) |

[`PhotoConversionTest`](core/src/test/kotlin/app/sart/core/PhotoConversionTest.kt) keeps this from
regressing on two CC0 photos.
</details>

## Project status

| Part | State |
|---|---|
| Engine (`:core`) | ✅ Built and tested on the JVM: 65 tests pass, including real-photo regression tests |
| Showcase images | ✅ Generated by the engine with the app's font, colour wash and whole-pixel cells |
| Android app (`:app`) | ✅ Compiles without errors or warnings against the Android 17 framework classes and the exact AndroidX versions it uses |
| Rendering | ✅ Checked with Android's own graphics library on the JVM (Robolectric): exports drawn in strips match a single full render pixel for pixel, and the preview draws visible cells exactly as a full render |
| On a device | ⚠️ **Not yet built into an APK or run on a phone**, because it was developed without the Android SDK. Real screenshots will follow. |

## Credits

- **Sample photos** from the [scikit-image](https://scikit-image.org/) sample data: `coffee`,
  `chelsea` and `eagle` (CC0; the eagle by Dayane Machado), and `rocket` (public domain, SpaceX).
- **[JetBrains Mono](https://github.com/JetBrains/JetBrainsMono)**: SIL Open Font License 1.1, see
  [`JetBrainsMono-OFL.txt`](app/src/main/assets/licenses/JetBrainsMono-OFL.txt).
- **[Material Symbols](https://github.com/google/material-design-icons)** icons: Apache License 2.0.

The project's own code doesn't have a license yet.
