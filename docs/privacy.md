# Privacy

maigo is designed to keep your listening habits and server credentials strictly under your control.

## Guarantees

- **Zero telemetry and zero analytics**: maigo includes no analytics, crash-reporting, advertising, or tracking SDKs.
- **No Google Play Services**: works on stock Android, GrapheneOS, LineageOS, and F-Droid builds without proprietary Google libraries.
- **Encrypted storage at rest**: the local SQLite database is encrypted with SQLCipher using a randomly generated 256-bit key protected by Android Keystore. Server credentials and tokens are also encrypted via Android Keystore.
- **Private listening mode**: suppresses `Now Playing` broadcasts, scrobbles, and local history entries.
- **Trusted certificates only**: maigo accepts the certificate authorities built into Android. Certificate authorities you install yourself in Android settings are not trusted, so a server with a certificate from a private authority will not connect. Plain `http://` addresses work for home servers, after an explicit confirmation.
- **No backups**: Android cloud backup and device-to-device transfer are turned off for maigo's data, so the encrypted database and credentials stay on this device.

## What maigo sends in the User-Agent

Every HTTP request carries a `User-Agent` header, in one of two forms.

For requests to your own server (API calls, cover art, streaming, downloads):

```
maigo/0.1.0+1 (Android 16; API 36; release) okhttp/5.5.1
```

It holds the app version and build number, the Android release, the API level, the build type, and the name and version of the HTTP library that sends the request (the `okhttp/` version in the example changes with the app release).

For any other destination (lyrics, external metadata, radio streams), it is only the major and minor version of the app:

```
maigo/0.1 (Android)
```

maigo never sends your device model, a device or advertising identifier, or your account name in this header.

## Permissions

| Permission | Reason |
|---|---|
| `INTERNET` | Stream music and sync metadata with your configured server |
| `ACCESS_NETWORK_STATE` | Detect connectivity changes for automatic offline fallback and sync |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep audio playback running reliably when the screen is off |
| `POST_NOTIFICATIONS` | Show media playback controls and offline download progress |
