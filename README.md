# ULTRA PLAYER

An Android video player starter project with a dark futuristic interface, Arabic/English labels, Media3 playback, and background playback through a MediaSession service.

## Features in this first build
- AndroidX Media3 / ExoPlayer playback using the device's supported decoders
- Open local video files through Android's document picker
- Media session service for background playback and system media controls
- Dark black / neon cyan and violet interface
- Arabic and English interface toggle
- Playback volume control (0–100%)

## Important playback note
The app does not artificially convert video to 4K or 8K. Actual resolution, frame rate, HDR, and codec support depend on the source file, Android device hardware, and available system decoders. The volume slider controls the player's output level and does not bypass the phone's system volume limit.

## Build an APK
GitHub Actions builds a debug APK on every push to the default branch and on manual workflow dispatch.

1. Open the **Actions** tab.
2. Select **Build ULTRA PLAYER APK**.
3. Open the latest successful run.
4. Download the **ULTRA-PLAYER-debug-apk** artifact.

The APK is a debug build for testing. A signed release build will require a signing key and secure GitHub Actions secrets.
