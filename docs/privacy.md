# Privacy

maigo is designed to keep your listening habits and server credentials strictly under your control.

## Guarantees

- **Zero telemetry and zero analytics**: maigo includes no analytics, crash-reporting, advertising, or tracking SDKs.
- **No Google Play Services**: works on stock Android, GrapheneOS, LineageOS, and F-Droid builds without proprietary Google libraries.
- **Encrypted storage at rest**: the local SQLite database is encrypted with SQLCipher using a randomly generated 256-bit key protected by Android Keystore. The server address, username, and password are encrypted separately with an Android Keystore key and are never written to the database, which holds only server metadata (name, type, version).
- **Cover art cache**: album covers are cached on the device in the app's private cache folder (`cache/covers`, 200 MB at most, oldest removed first). Files are named by a hash of the server id, cover id and image size; neither the names nor the keys hold the username or the authentication token. The folder is erased with the other maigo data when maigo is reset.
- **Cached library data**: what the screens show (the home quick picks and albums, the library lists, the album, artist and playlist pages, the favorites, the search results) is kept in the encrypted database so it stays visible without a connection. A page is refreshed after 15 minutes and on pull to refresh. It is erased with the database on a reset, and, with the covers and the credentials of that server, when the server rejects the saved credentials.
- **Favorites waiting to be sent**: a favorite changed without a connection is kept in the encrypted database until the server receives it, then removed from the queue. **Sign out** erases it.
- **Recent searches and pinned items**: the last ten searches and the items pinned in the library are kept in the encrypted database, for that server only. They stay on the device and are erased on sign-out. **Clear cache** keeps the pinned items.
- **Preferences**: the album view (grid or list) and the sorts of the library and favorites are kept in a small settings file on the device. It holds no account, server or listening data and is erased on sign-out.
- **Password never sent**: maigo authenticates with a token and a fresh random salt on each request, so the password itself does not travel over the network.
- **No data to the developers**: maigo sends nothing to them or to any third-party service. Your data stays on your device and your server.
- **Private listening mode (planned)**: will suppress `Now Playing` broadcasts, scrobbles, and local history entries.
- **Trusted certificates only**: maigo accepts the certificate authorities built into Android. Certificate authorities you install yourself in Android settings are not trusted, so a server with a certificate from a private authority will not connect. Plain `http://` addresses work for home servers, after an explicit confirmation.
- **Sign-out**: **Sign out** in the settings erases everything maigo kept for that server: the cached data, the covers, the pinned items, the favorites waiting to be sent, the recent searches and the saved credentials. **Clear cache** erases only the cached data and the covers.
- **External links**: the source code link in the settings opens in your browser only when you tap it; maigo fetches nothing before. The licenses and the server logos (Navidrome, Subsonic, Gonic) ship inside the app: showing them makes no request.
- **No backups**: Android cloud backup and device-to-device transfer are turned off for maigo's data, so the encrypted database and credentials stay on this device.

## What maigo sends in the User-Agent

Every HTTP request carries a `User-Agent` header, in one of two forms.

For requests to your own server (today, the connection check, the library, search and favorites data and cover art; later, streaming and downloads, planned):

```
maigo/0.1.0+1 (Android 16; API 36; release) okhttp/5.5.1
```

It holds the app version and build number, the Android release, the API level, the build type, and the name and version of the HTTP library that sends the request (the `okhttp/` version in the example changes with the app release).

For any other destination (none exists yet; lyrics, external metadata, and radio streams are planned), it is only the major and minor version of the app:

```
maigo/0.1 (Android)
```

maigo never sends your device model, a device or advertising identifier, or your account name in this header.

## Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Connect to your configured server (album lists, playlists and cover art today; streaming is planned) |
| `ACCESS_NETWORK_STATE` | Check whether the device has a network connection, to show the offline banner and to refresh the screen on display when the connection returns |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep audio playback running reliably when the screen is off |
| `POST_NOTIFICATIONS` | Show media playback controls (planned) and offline download progress (planned) |
