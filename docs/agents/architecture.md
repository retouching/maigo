# Architecture

## Gradle Module Graph

```text
:app
 ├── :feature:{home,search,library,favorites,player,history,radio,server,settings}   (only `home` and `server` hold code; `favorites` is declared and still empty)
 │    ├── :core:designsystem ── :core:model
 │    ├── :core:data
 │    ├── :core:common ── :core:model
 │    └── :core:media (player/radio/home only)
 └── :core:*
      ├── :core:data ── :core:database, :core:network, :core:media, :core:common, :core:model
      ├── :core:media ── :core:network, :core:common, :core:model
      ├── :core:network ── :core:common, :core:model
      ├── :core:database ── :core:common, :core:model
      ├── :core:security ── :core:common
      └── :core:testing (testImplementation / androidTestImplementation only)
```

## App Wiring (`:app`)
- `di/AppModule` binds `DispatcherProvider` (`DefaultDispatcherProvider`) and `Clock` (`SystemClock`). It also provides the `@ApplicationScope` `CoroutineScope` (`SupervisorJob() + dispatchers.default`, from `:core:common`), the only long-lived scope of the app; inject it for work that must outlive a screen. `SecretRedactor` and `AppLogger` come from `SecurityModule` in `:core:security`.
- `MainActivity` installs the splash, then shows `MaigoApp`: the startup loader while `StartupState.Loading`, `StartupFailureScreen` on `Failed`, otherwise `MaigoNavHost`. The host stays composed when the state moves from `NeedsServer` to `Ready`; its start destination is read once.
- Routes are `@Serializable` objects: `AddServerDestination` (`:feature:server`) and `HomeDestination` (`:feature:home`, wired by its `homeScreen()` extension). Saving a server navigates to the home with `popUpTo(AddServerDestination) { inclusive = true }`, so Back on the home closes the app.
- `res/xml/network_security_config.xml` allows cleartext (home servers on `http://`, confirmed in the add-server dialog) and trusts the system CAs only. `generateLocaleConfig = true` with `res/resources.properties` (`unqualifiedResLocale=en`) gives per-app language support for `en` and `fr`.

## Convention Plugins (`build-logic/`)
- `maigo.jvm.library` — pure Kotlin JVM module (`allWarningsAsErrors`, JUnit 5).
- `maigo.android.library` — Android library (`minSdk 26`, `compileSdk 37`, Kotlin strict flags, Lint).
- `maigo.android.application` — `:app` configuration (R8 full mode, shrinking, reproducible metadata disabled).
- `maigo.android.compose` — Compose compiler plugin + Compose BOM.
- `maigo.android.hilt` — KSP + Hilt.
- `maigo.quality` — Detekt + ktlint wired to root configs.

## HTTP Client and User-Agent
- OkHttp by default: all HTTP traffic goes through the single `OkHttpClient` provided by `:core:network` (Coil 3 via `OkHttpNetworkFetcherFactory(client)`, Media3 via `OkHttpDataSource.Factory(client)`, downloads through the same client). No `OkHttpClient.Builder()` or `OkHttpClient()` outside `:core:network` (Konsist rule in `ArchitectureTest`).
- `:feature:home` holds the home screen (`HomeRoute`, `HomeScreen`, `HomeViewModel`, `HomeMapper`, `HomeUiState`). It reads `HomeRepository` (`:core:data`: `observeHome`, `refresh`; Room only, plus one network refresh of the three album lists, the favorites and the playlists), `ServerRepository` (user name) and `ConnectivityStatus`, and never sees `:core:network` or `:core:database`. `HomeRepository` is bound in `DataModule`.
- `ConnectivityModule` (`:core:data` `di/`) binds `ConnectivityMonitor` (`AndroidConnectivityMonitor`, a singleton holding two network callbacks: the default network and a non-VPN INTERNET request); `ServerReachability` and `ConnectivityStatus` are injectable singletons next to it. The module also provides the `ConnectivityManager`. The androidTest `TestConnectivityModule` replaces it with an always-online monitor. `MaigoApp` (`:app`) shows `MaigoConnectivityBanner` from `ConnectivityBannerViewModel`.
- Covers (`:app` `cover/`): `CoilModule` provides the singleton `ImageLoader` (`MaigoApplication` implements `SingletonImageLoader.Factory` and returns it): `serviceLoaderEnabled(false)`, `OkHttpNetworkFetcherFactory` on the single client, disk cache `cacheDir/covers` (200 MB), default memory cache. Models are `CoverArt(serverId, coverArtId)`: `CoverFetcher` asks `CoverArtUrls` (`:core:data`, credentials cached in memory per server with a single-flight read, `clear()` on reset) for the signed `getCoverArt` URL, then delegates to the network fetcher found with `imageLoader.components.newFetcher` and forces `diskCacheKey = <serverId>/<coverArtId>/<sizePx>`. `CoverKeyer` gives the memory cache the same key, so the token, the salt (fresh on every URL) and the user name are never in a cache key, a disk file name or the journal (`CoverFetcherTest` checks the cache directory). `sizePx` is the larger pixel side of the request size: `MaigoCover` requests its displayed size in px (`ImageRequest.size`), and `CoverKey.DEFAULT_SIZE_PX` (512) applies when the size is not in pixels. Every displayed size is its own cache entry. `CoverCacheCleaner` (`:core:data` interface, `CoilCoverCacheCleaner` in `:app`) clears the Coil memory and disk caches; `DefaultAppDataResetter` calls it last. The server's `Cache-Control` headers drive Coil's disk cache freshness.
- The User-Agent is always built by `UserAgent` (`full(name, version)` and `short()`); no `"User-Agent"` literal and no string starting with `maigo/` outside `UserAgent.kt` and `UserAgentInterceptor.kt`. The last token of the full form names the HTTP stack that really sends the request: `okhttp/<OkHttp.VERSION>` via the interceptor. A non-OkHttp stack must call `full` with its own name and version.
- Coil 3 registers its own `OkHttpNetworkFetcherFactory` (own client, own User-Agent) through ServiceLoader when `coil-network-okhttp` is on the classpath, and the Konsist rule cannot see it: build the `ImageLoader` with `serviceLoaderEnabled(false)` and `components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }`.
- `UserAgentInterceptor` is installed with `addNetworkInterceptor`, so the header is recomputed on every hop and replaces any header set by OkHttp, Coil, Media3 or the caller. A redirect to another origin gets the short form.
- Form selection by origin: `KnownServerOrigins` (an `Origin(scheme, host, port)` set, thread-safe) holds the saved servers and the origins under validation. The match is on the full origin, never the host alone. Unknown origins always get the short form.
- Origin lifecycle: `DefaultServerRepository.refreshSavedOrigins()` is the single writer of the saved set (under a lock): it re-derives it from the stored row and its credentials on every `observeCurrentServer` emission and after `addServer`, and empties it when the credentials cannot be read or the database read fails. `DefaultAppDataResetter` empties it on a reset. `validate` wraps the ping in `KnownServerOrigins.whileValidating`: the origin is known only while the ping runs (counted per origin, so overlapping validations do not end each other) and is forgotten on success, failure and cancellation alike; `addServer` is what makes it saved.
- Redirects: the shared client keeps `followRedirects(false)` and `followSslRedirects(false)`, since a followed redirect would resend `u`, `t` and `s`, possibly in clear text. `OpenSubsonicProvider.ping` handles a 3xx itself, at most once: it follows only a `Location` that resolves to `https` on the same host (case-insensitive, IDN-normalised) and the same path (the port may differ). It rebuilds the request on the new origin with a fresh salt and token and never reuses the `Location` query. The https origin goes through `KnownServerOrigins.whileValidating` so it gets the full User-Agent. Every other redirect (other host, https to http, other path, second hop) is `DomainError.RedirectNotFollowed`. `PingResult.baseUrl` carries the address that answered, so `validate` returns the https URL after an upgrade and the saved server never goes back to clear text.
- Catalog reads (`CatalogReader`, inherited by `MusicProvider`, implemented by `OpenSubsonicCatalog` and delegated to by `OpenSubsonicProvider`): `scanStatus`, `openSubsonicExtensions`, `searchPage(kind, offset, size)` (empty `search3`), `albumList(type, size, offset)` (`AlbumListType`: alphabetical, recent, frequent, newest) and `album` (fallback), `artistsIndexLastModified`, `starred`, `playlists`, `playlist`. `MusicProvider.coverArtUrl(credentials, id, sizePx)` builds a `getCoverArt` URL with fresh auth parameters and no network call (null when the base URL does not parse); the URL holds the token, so it is never logged and never a cache key. Catalog reads go only to the saved base URL with a fresh salt per call (`SubsonicAuth.signedRequest`), never follow a redirect (3xx is `RedirectNotFollowed`) and decode the body as a stream (`StreamedCalls`) capped at 8 MiB (`ServerError` beyond that; the ping keeps its own 1 MiB cap). Codes 0 and 70 on `getScanStatus`, `getOpenSubsonicExtensions` and `getArtists` mean "endpoint absent" (null or empty); otherwise 40 is `Unauthorized`, 50 is `Forbidden`, 41 is `ServerError(41)` and 70 is `NotFound`. Catalog DTOs are public, every field has a default, unknown keys are ignored, and `path`, `comment` and `artistImageUrl` are never declared. Dates stay ISO strings in the DTOs; `:core:data` converts them.
- The cleartext consent decision has one source: `ServerRepository.needsCleartextConsent(rawUrl)`, backed by `UrlNormalizer`. The add-server view model calls it and parses nothing itself.
- `AndroidAppLogger` drops debug and info in release builds (`AppInfo.buildType == "release"`): Logcat only gets warnings and errors there.
- `SecretRedactor` masks the `u`, `p`, `t` and `s` query values (and their long names) and `Authorization`/`Cookie` headers. Its literal-secret provider is empty in production: call sites log exception class names only, never a message that can echo a host, username or password.
- Konsist (`ArchitectureTest`) also bans, outside `:core:network`, `DefaultHttpDataSource`, `CronetDataSource`, `HttpURLConnection`, `openConnection(`, `java.net.http` and `WebView.loadUrl`: a stack that needs one must be justified and call `UserAgent.full` with its own name.
- `AppInfo` (`:core:common`) is provided by `:app` (`AppModule`) from `BuildConfig` and `Build.VERSION`.

## Multi-Backend Readiness
- `:core:network` defines a protocol-agnostic `MusicProvider` interface.
- V1 implements `OpenSubsonicProvider` (Navidrome, Gonic, Airsonic).
- Room keys synced entities by `(serverId, remoteId)` referencing `ServerEntity(id, type, baseUrl, ...)` so adding `JellyfinProvider` in V2 requires zero UI, database, or media rewrites.
