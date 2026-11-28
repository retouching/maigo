package party.maigo.music.core.database

import java.io.File
import java.security.SecureRandom
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.SecretStore

/**
 * Thrown when the database file exists but its passphrase is gone from the [SecretStore]
 * (typically a lost Keystore key). The data cannot be read; a new key is never generated silently.
 */
class DatabaseKeyLostException(message: String) : IllegalStateException(message)

/**
 * Supplies the 256-bit SQLCipher passphrase stored under [KEY] in the [SecretStore].
 *
 * A first launch (no stored key, no database file) generates and stores a random key. A stored key
 * is returned as is. A missing key with an existing database file is a lost key and fails with
 * [DatabaseKeyLostException].
 */
class DatabasePassphrase(
    private val secretStore: SecretStore,
    private val databaseFile: File,
    private val logger: AppLogger,
    private val random: SecureRandom = SecureRandom()
) {
    private val mutex = Mutex()

    /** Returns a fresh copy of the passphrase. The caller owns it and should zero it after use. */
    suspend fun obtain(): ByteArray = mutex.withLock {
        secretStore.read(KEY) ?: if (databaseFile.exists()) {
            logger.error(TAG, "Database passphrase is missing while the database file exists")
            throw DatabaseKeyLostException("Database passphrase is missing but the database file exists")
        } else {
            ByteArray(LENGTH).also {
                random.nextBytes(it)
                secretStore.write(KEY, it)
            }
        }
    }

    companion object {
        const val KEY = "db/passphrase"
        const val LENGTH = 32
        private const val TAG = "DatabasePassphrase"
    }
}
