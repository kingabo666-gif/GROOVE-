gradle/wrapper/gradle-wrapper.properties# GROOVE-
# Groove Music Player

A customizable Android music player with a dark, high-contrast interface.

## Features
- Browse and play music indexed on the phone
- Add an audio file through Android's system file picker
- Filter local songs by name
- Open YouTube Music search results in the installed app or browser
- Choose from 10 accent-color player skins and 10 animated visualizer styles
- Play, pause, and skip tracks

## Project
Groove Android Music Player

YouTube Music search opens YouTube Music (or a browser) for playback. Groove
does not stream or download YouTube Music audio itself. Remote control between
Groove devices is not included yet; it requires a hosted pairing service.

## Build

Build the debug APK with Gradle:

```sh
./gradlew assembleDebug
```