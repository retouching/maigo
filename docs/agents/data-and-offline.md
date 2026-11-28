# Data, Encryption & Offline-First Sync

## Encrypted Room (`:core:database`)
- Room opens through **SQLCipher for Android** using a random 256-bit key stored in Android Keystore via `:core:security`'s `SecretStore` (key `db/passphrase`).
- `PassphraseOpenHelperFactory` resolves the passphrase lazily on the first open, on Room's background query thread (no `runBlocking`: the suspend read runs on `DispatcherProvider.io` and the thread waits on a `CompletableFuture`).
- SQLCipher keeps the passphrase array for its pooled WAL connections, so it is zeroed (`fill(0)`) when the helper is closed, not right after the first open.
- First launch (no key, no database file) generates 32 `SecureRandom` bytes. A missing key while the database file exists is a lost Keystore key: `DatabasePassphrase` logs an error and throws `DatabaseKeyLostException`, and never regenerates a key.
- Nothing is cached after a failed open: `PassphraseOpenHelperFactory` opens the SQLCipher file inside its own `open()`, and on any failure (lost key, wrong key, damaged file) closes the delegate and zeroes the key. The next query reads the passphrase and opens the file again.
- `MaigoDatabaseHolder` (`@Singleton`) owns the Room instance. `close()` drops it and `closeAndDeleteFiles()` also deletes the file and its `-wal`, `-shm` and `-journal` companions; the next `holder.database` access builds a new instance. Never inject `MaigoDatabase`: each DAO is provided as a delegating `Holder*Dao` (`HolderServerDao`) that resolves `holder.database` on every call. Flows are `holder.generation.flatMapLatest { ... }`: `close()` bumps the generation, so a collector running during a reset switches to the rebuilt database. Room's `close()` waits for queries in flight; a call that already holds the old instance fails afterwards. Add one delegate for every new DAO.
- WAL mode enabled, `exportSchema = true` under `core/database/schemas/`, explicit `Migration` objects for every version bump, never `fallbackToDestructiveMigration()` in production.
- Use FTS4/FTS5 virtual tables for instant local search across tracks, artists, and albums.
- `ServerEntity` (`servers` table) holds metadata only: `id`, `type`, `name`, `server_type`, `server_version`, `api_version`, `open_subsonic`, `created_at`. URL, username and password never go in Room (a Konsist rule forbids `baseUrl`/`username`/`password` in `@Entity` classes); they are one JSON entry under the `SecretStore` key `server/<id>/credentials`.
- `SecretStore` (interface in `:core:common`) is implemented by `FileSecretStore` (`:core:security`): one private file written atomically, one AES-256-GCM entry per key (random IV), keys in clear. `KeystoreSecretCipher` holds the non-exportable Keystore key. Keys in use: `db/passphrase` and `server/<id>/credentials`.
- Local `PlaylistFolderEntity` supports organizing playlists into folders client-side.

## Startup Failure & Reset
- `observeCurrentServer()` maps a Room failure to `ServerState.Failed(cause)` through `Throwable.toStorageError()` (`:core:database`, whole cause chain): `DatabaseKeyLostException` gives `StorageKeyLost`; `SQLiteFullException`, `ErrnoException(ENOSPC)` or an `IOException` mentioning ENOSPC give `StorageFull`; `SQLiteDatabaseCorruptException`, SQLCipher's `SQLiteNotADatabaseException` or "file is not a database" (also a wrong key) give `StorageCorrupted`; anything else gives `StorageError`. `Failed` ends the flow. `StartupViewModel` (`:app`) collects it for its whole life and collects it again on « Try again ».
- The startup screen has a title and text per cause. The reset is offered only after a retry has failed, and never for `StorageFull` (freeing space fixes it). `AppDataResetter` (`:core:data`, `DefaultAppDataResetter`) runs on `io`, non-cancellable: it deletes the database through the holder first, then calls `SecretStore.clear()`, then deletes the database once more (a query made in between would have recreated it with the deleted key). That order means a failed `clear()` leaves the old key with no database file (a fresh database is keyed with it), never a database without its key. Afterwards a new collection creates an empty database with a new key, and the app goes to the add-server screen.
- `SecretStore.clear()` removes every secret and the Keystore key: `FileSecretStore` deletes its file, the `AtomicFile` leftovers and the `.corrupt` copy, calls `SecretCipher.destroyKey()` (a broken Keystore alias is regenerated on the next write instead of failing again), then throws `IOException` if a file is still there.
- Every new persistent store (DataStore, media cache, downloads) must be erased by `DefaultAppDataResetter`, with a test.
- Android backups and device-to-device transfers are disabled (`allowBackup="false"`; `data_extraction_rules.xml` for Android 12+ and `backup_rules.xml` below exclude every domain): the encrypted files would be unreadable without the Keystore key anyway.

## Offline-First SSOT (`:core:data`)
- UI reads exclusively from Room `Flow`s.
- Network sync writes into Room inside transactions; incremental refresh runs on pull-to-refresh or manual refresh in Online Mode.
- Offline mutations (favorites, scrobbles) write optimistically to Room + `PendingActionEntity` outbox and flush when Online Mode is active and connectivity returns.

## Modes
- **Online / Offline toggle**: persisted in DataStore; Offline Mode short-circuits all network calls cleanly and dims uncached tracks and radio stations in the UI.
- **Private listening mode**: suppresses `Now Playing` (`scrobble?submission=false`), scrobbles (`scrobble?submission=true`), and local listening history writes.
