# Data, Encryption & Offline-First Sync

## Encrypted Room (`:core:database`)
- Room opens through **SQLCipher for Android** using a random 256-bit key stored in Android Keystore via `:core:security`'s `SecretStore` (key `db/passphrase`).
- `PassphraseOpenHelperFactory` resolves the passphrase lazily on the first open, on Room's background query thread (no `runBlocking`: the suspend read runs on `DispatcherProvider.io` and the thread waits on a `CompletableFuture`).
- SQLCipher keeps the passphrase array for its pooled WAL connections, so it is zeroed (`fill(0)`) when the helper is closed, not right after the first open.
- First launch (no key, no database file) generates 32 `SecureRandom` bytes. A missing key while the database file exists is a lost Keystore key: `DatabasePassphrase` logs an error and throws `DatabaseKeyLostException`, and never regenerates a key.
- WAL mode enabled, `exportSchema = true` under `core/database/schemas/`, explicit `Migration` objects for every version bump, never `fallbackToDestructiveMigration()` in production.
- Use FTS4/FTS5 virtual tables for instant local search across tracks, artists, and albums.
- Local `PlaylistFolderEntity` supports organizing playlists into folders client-side.

## Offline-First SSOT (`:core:data`)
- UI reads exclusively from Room `Flow`s.
- Network sync writes into Room inside transactions; incremental refresh runs on pull-to-refresh or manual refresh in Online Mode.
- Offline mutations (favorites, scrobbles) write optimistically to Room + `PendingActionEntity` outbox and flush when Online Mode is active and connectivity returns.

## Modes
- **Online / Offline toggle**: persisted in DataStore; Offline Mode short-circuits all network calls cleanly and dims uncached tracks and radio stations in the UI.
- **Private listening mode**: suppresses `Now Playing` (`scrobble?submission=false`), scrobbles (`scrobble?submission=true`), and local listening history writes.
