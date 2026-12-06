# ULTRA PLAYER 2.2.0

A premium Android video player built with Kotlin, Jetpack Compose and AndroidX Media3.

## Included in this release
- Media3 playback using the device's available hardware/software decoders
- Multi-file selection and a recent-video library
- Saved playback position for recently opened videos
- Background playback through a MediaSession service
- System media controls and notification integration
- External SRT and WebVTT subtitle loading
- Playback speed presets from 0.5x to 2x
- Seek bar, queue controls, double-tap seeking and horizontal swipe seeking
- Fullscreen volume and brightness gestures without persistent on-screen sliders
- Long-press to reveal playback controls; a normal tap leaves the video unobstructed
- Stop and clear playback when exiting the app or removing its task
- Fit, zoom and fill video display modes
- Android Picture-in-Picture on supported devices
- Immersive full-screen mode and screen-brightness control
- Equalizer presets, bass enhancement and virtual surround when supported by the device
- Sleep timer
- Arabic and English interface
- Dark black, cyan and violet visual theme

## Playback and audio compatibility
The player uses Android Media3 and the codecs exposed by the device. It does not transcode or invent higher resolution. Actual 4K/8K playback, HDR, frame rate and container/codec support depend on the device, firmware, source file and available decoder. Audio effects are hardware/vendor dependent and may be unavailable on some phones. Player volume remains within the normal system audio path; it does not bypass Android's volume protections.

## Build
GitHub Actions runs unit tests and produces:
- app-debug.apk: installable test build
- app-release-unsigned.apk: unsigned release output; it must be signed before public distribution

Open the repository's Actions tab, choose the latest successful ULTRA PLAYER - Build and Test run, and download the ULTRA-PLAYER-v2.2.0-APKs artifact.

## Technology
- Android Gradle Plugin 8.10.0
- Kotlin 2.2.0
- AndroidX Media3 1.11.1
- Android compile SDK 36, Java 17
- Jetpack Compose (Compose BOM 2024.12.01)
- Java 17
