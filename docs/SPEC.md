# S-Art — product & engineering brief

This is the brief the project was built from: an improved version of the original one-line request
("an Android app which does fast transformations of images into ASCII art, with a lean design,
intuitive to use, takes image input from the user and lets the user decide which symbols can be used").

## Role

Senior Android developer bootstrapping the empty `s-art` repository.

## Goal

A native Android app that quickly turns images into ASCII art. It has a lean, intuitive UI, and the
user chooses which characters the art may use.

## Stack

- Kotlin, Jetpack Compose + Material 3, single activity, MVVM (ViewModel + StateFlow), coroutines.
- Only AndroidX/Compose dependencies. Gradle Kotlin DSL, version catalog, Gradle wrapper.
- minSdk 28 (Android 9, so `ImageDecoder` handles EXIF rotation, HEIF and downsampling everywhere).
  Compile and target the latest stable SDK.

## Features

1. **Image input:** use the system Photo Picker (no storage permission), take a camera photo, and
   accept images shared from other apps (`ACTION_SEND image/*`).
2. **Character set:** start from presets (Classic, Detailed, Blocks, Dots, Binary) or type your own.
   The app sorts characters by measured glyph density, so the user can enter them in any order, and
   removes duplicates. Characters that don't fit the monospace grid are skipped and reported.
   Include an invert toggle.
3. **Controls:** output width in columns, invert, and charset. Nothing else.
4. **Live preview:** re-convert on every change, off the main thread, and cancel stale jobs. The
   monospace preview fits the screen and supports pinch-zoom, pan and double-tap.
5. **Export:** copy to clipboard, share as text, share as a PNG image, and save the PNG.

## Performance

- Downsample when decoding (long side ≤ 1600 px) and never hold a full-resolution bitmap.
- Convert by area-averaging luminance from a single pixel array, with aspect correction for
  monospace cells.
- The converter is pure Kotlin with no Android dependencies, so it can be unit-tested on the JVM.

## UX

- One screen: the preview on top, a compact control panel below, input actions in the top bar and
  output actions in the bottom bar.
- The empty state is a single clear call to action.
- Dynamic colour and dark theme. Icons have content descriptions.
- State survives rotation, and settings are remembered between launches.

## Quality

- Unit tests for the converter and charset logic.
- `./gradlew test assembleDebug` passes.
- A README covers features, architecture and the build.

## Out of scope

Live camera/video ASCII, accounts/cloud, analytics.
