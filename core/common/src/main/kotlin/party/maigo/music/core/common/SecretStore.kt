package party.maigo.music.core.common

/**
 * Keystore-backed storage for small secrets (credentials, database passphrase).
 */
interface SecretStore {
    suspend fun read(key: String): ByteArray?

    suspend fun write(key: String, value: ByteArray)

    suspend fun delete(key: String)

    /**
     * Removes every stored secret and the key that protects them, so nothing stored before can be read again.
     * Used when the user resets the app. Throws when something could not be removed.
     */
    suspend fun clear()
}
