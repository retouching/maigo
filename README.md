<p align="center">
  <img alt="maigo, a fast, private, offline-first Navidrome client for Android" src="docs/assets/header.png" width="1200">
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.4-7F52FF">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <img alt="License Apache-2.0" src="https://img.shields.io/badge/license-Apache--2.0-blue">
</p>

`maigo` connects to any Navidrome or OpenSubsonic server and keeps what it has shown (the home, the library, the album, artist and playlist pages, the favorites, the searches) in an encrypted database, and the covers in a local cache, so it stays visible without a network connection. Four tabs (Home, Search, Library, Favorites) cover search over the device and the server, a library with pins, filters and sort, and favorites that can be changed offline and are sent to the server once it is reachable. Playback and downloads are planned. On first launch it asks for your server address, username, and password. The interface is available in English and French. It ships with zero telemetry, zero tracking, and no Google Play Services dependency.

maigo is an independent client, not affiliated with or endorsed by the Navidrome, Subsonic or Gonic projects. Its source code is published under the Apache 2.0 license at [github.com/retouching/maigo](https://github.com/retouching/maigo).

## Build

Prerequisites: Android SDK (`ANDROID_HOME` configured) and JDK 21+ (Gradle auto-provisions JDK 21 if needed).

```bash
./gradlew assembleDebug
./gradlew assembleRelease
```

## Commands

| Command | Purpose |
|---|---|
| `./gradlew assembleDebug` | Build debug APK |
| `./gradlew assembleRelease` | Build minified release APK (R8 full mode) |
| `./gradlew ktlintCheck` | Check Kotlin code formatting |
| `./gradlew detekt` | Run static analysis rules |
| `./gradlew lintDebug` | Run Android Lint checks |
| `./gradlew testDebugUnitTest` | Run JVM unit, integration, and architecture tests |
| `./gradlew connectedDebugAndroidTest` | Run instrumented UI and E2E tests on a device or an emulator |

## Documentation

- [Usage](docs/usage.md): first launch and server connection, the four tabs and the pages they open, the home, the library, search, favorites (also offline), the settings (sign-out, cache, licenses and their search), languages, and startup data errors and reset. The Online/Offline toggle, downloads vs cache, and private listening mode are planned.
- [Building from source](docs/building.md): SDK setup, debug/release builds, and signing.
- [Privacy](docs/privacy.md): zero-telemetry guarantees, encrypted local storage, and permissions.
