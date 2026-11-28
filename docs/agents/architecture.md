# Architecture

## Gradle Module Graph

```text
:app
 ├── :feature:{home,search,library,player,history,radio,server,settings}
 │    ├── :core:designsystem ── :core:model
 │    ├── :core:data
 │    ├── :core:common ── :core:model
 │    └── :core:media (player/radio/home only)
 └── :core:*
      ├── :core:data ── :core:database, :core:network, :core:security, :core:media, :core:common, :core:model
      ├── :core:media ── :core:network, :core:common, :core:model
      ├── :core:network ── :core:common, :core:model
      ├── :core:database ── :core:common, :core:model
      ├── :core:security ── :core:common
      └── :core:testing (testImplementation / androidTestImplementation only)
```

## App Wiring (`:app`)
- `di/AppModule` binds `DispatcherProvider` (`DefaultDispatcherProvider`) and `Clock` (`SystemClock`). `SecretRedactor` and `AppLogger` come from `SecurityModule` in `:core:security`.
- `MainActivity` installs the splash, then shows `MaigoApp`: the startup loader while `StartupState.Loading`, `StartupFailureScreen` on `Failed`, otherwise `MaigoNavHost`. The host stays composed when the state moves from `NeedsServer` to `Ready`; its start destination is read once.
- Routes are `@Serializable` objects: `AddServerDestination` (`:feature:server`) and `HomeDestination` (provisional home in `:app`). Saving a server navigates to the home with `popUpTo(AddServerDestination) { inclusive = true }`, so Back on the home closes the app.
- `res/xml/network_security_config.xml` allows cleartext (home servers on `http://`, confirmed in the add-server dialog) and trusts the system CAs only. `generateLocaleConfig = true` with `res/resources.properties` (`unqualifiedResLocale=en`) gives per-app language support for `en` and `fr`.

## Convention Plugins (`build-logic/`)
- `maigo.jvm.library` — pure Kotlin JVM module (`allWarningsAsErrors`, JUnit 5).
- `maigo.android.library` — Android library (`minSdk 26`, `compileSdk 37`, Kotlin strict flags, Lint).
- `maigo.android.application` — `:app` configuration (R8 full mode, shrinking, reproducible metadata disabled).
- `maigo.android.compose` — Compose compiler plugin + Compose BOM.
- `maigo.android.hilt` — KSP + Hilt.
- `maigo.quality` — Detekt + ktlint wired to root configs.

## Multi-Backend Readiness
- `:core:network` defines a protocol-agnostic `MusicProvider` interface.
- V1 implements `OpenSubsonicProvider` (Navidrome, Gonic, Airsonic).
- Room keys synced entities by `(serverId, remoteId)` referencing `ServerEntity(id, type, baseUrl, ...)` so adding `JellyfinProvider` in V2 requires zero UI, database, or media rewrites.
