# Video Rotation Fixer

A native Android app for fixing sideways video playback and making quick edits on your device. The current source is version 0.4.11 and supports Android 8.0 and newer.

- Fix rotation metadata on supported MP4 files without re-encoding.
- Preview and apply rotation, crop to common aspect ratios, trim clips, and change playback speed.
- Adjust export resolution, frame rate, and bitrate. Mute, extract, or replace audio.
- Set a target file size or convert clips to MP4, MOV, WebM, or GIF.

## Build the app

Open this project in Android Studio with Android SDK Platform 36 and JDK 17 or newer, or run the included Gradle wrapper. Use `gradlew.bat :app:assembleDebug` on Windows and `./gradlew :app:assembleDebug` on Linux or macOS. The debug APK is written to `app/build/outputs/apk/debug/`.

Video Rotation Fixer uses AndroidX Media3, Material Components for Android, and GIF Encoder. Dependency notices are available under **Settings → Open source licenses** in the app.
