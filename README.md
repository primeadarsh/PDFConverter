# PDF Converter

**Turn photos into a single PDF on Android.** No ads, account, or internet connection required.

**[Download the Android APK](https://github.com/primeadarsh/PDFConverter/releases/download/v1.1-beta/PDFConverter-v1.1-beta.apk)** · v1.1 beta · Android 9+ · 17.52 MB · [Release notes](https://github.com/primeadarsh/PDFConverter/releases/tag/v1.1-beta)

Open the downloaded APK on your Android phone to install it. If you have a development build, export important PDFs before switching. A different signing key may prevent an in-place update, and uninstalling clears app history and drafts.

## Why I built it

I often need to turn a few photos of handwritten assignments into one PDF. While looking through converters on Google Play, I kept running into ads that interrupted a simple task. I wanted to pick my pages, put them in order, and share the result without waiting through an ad or uploading my notes to a server.

PDF Converter keeps that workflow on the phone. Each photo fills its own page by default, so a landscape diagram can sit between two portrait pages without losing its edges or gaining a thick white border.

## Create a PDF

1. Tap **Choose images** and select your photos or screenshots.
2. Drag pages into order. Use **Edit** to crop, rotate, or remove a page.
3. Enter a filename. Keep **Fit image** with **White margins** off for borderless pages. Choose A4 or US Letter for fixed-size paper.
4. Tap **Create PDF**. Preview the result, save a copy to your device, or share it.

The app remembers your draft between sessions. History lets you reopen, rename, share, or delete a PDF. Version 1.1 resets the page layout to borderless once on upgrade and remembers your choices afterward.

## Image quality

| Preset | Maximum long edge | JPEG quality |
| --- | ---: | ---: |
| Compact | 1,280 px | 68 |
| Standard | 2,200 px | 85 |
| High | 3,400 px | 94 |

Smaller images retain their dimensions. Export re-encodes images as JPEG and flattens transparency onto white. Fixed paper sizes can leave empty space when a photo has a different shape.

## Privacy and storage

Conversion runs locally. The app requests no internet or broad storage permission. It keeps private copies of selected images for the draft and stores generated PDFs in app history. Clear the draft to remove its copies. Save important PDFs outside the app before uninstalling. Sharing or exporting sends a copy to the destination you choose.

## Build from source

**v1.1 beta** · Android 9 or later · Kotlin · Jetpack Compose · Material 3

Open the repository root in Android Studio with JDK 17 and Android SDK Platform 35. Allow Gradle to download dependencies on the first sync, then select a device and run the app.

| Task | Windows | macOS / Linux |
| --- | --- | --- |
| Debug APK | `.\gradlew.bat :app:assembleDebug` | `./gradlew :app:assembleDebug` |
| Device tests | `.\gradlew.bat :app:connectedDebugAndroidTest` | `./gradlew :app:connectedDebugAndroidTest` |

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Device tests require a connected phone or running emulator.

## How it works

- [StudioModel](app/src/main/java/studio/glass/pdf/StudioModel.kt) manages drafts, settings, and document history.
- [Conversion](app/src/main/java/studio/glass/pdf/Conversion.kt) applies camera orientation, manual edits, and page sizing.
- [JpegPdfWriter](app/src/main/java/studio/glass/pdf/JpegPdfWriter.java) streams one page at a time into a PDF 1.4 document.
- [ConversionTest](app/src/androidTest/java/studio/glass/pdf/ConversionTest.kt) covers crop, rotation, page order, margins, and rendered page dimensions.

The standalone writer passed rendered corner and center checks on landscape, portrait, and square pages. The Android debug and release builds succeeded, and the beta APK signature was verified. Device testing is pending. Release lint was skipped because the lint dependency was unavailable offline.

## Feedback

Please include your Android version, export settings, and steps to reproduce any issue. Use sample images without personal information.
