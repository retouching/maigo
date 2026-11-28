package party.maigo.music.core.common

/**
 * Keystore-backed storage for small secrets (credentials, database passphrase).
 */
interface SecretStore {
    suspend fun read(key: String): ByteArray?

    suspend fun write(key: String, value: ByteArray)

    suspend fun delete(key: String)
}
