# Groove Music Player

## Features
- Android launcher app with local music playback and album artwork
- Search the local library by song or artist
- Save tracks on-device, share audio, and receive shared tracks from other apps
- Open song and artist searches in YouTube Music (the official service handles playback)
- Ten selectable color themes, saved between launches

## Project
Groove Android Music Player

## Build

Build the debug APK with Gradle:

```sh
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
Sharing uses Android's share sheet and its installed targets; Groove does not host or sync music files.
