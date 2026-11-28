package party.maigo.music.core.security

/**
 * Symmetric authenticated cipher used by [FileSecretStore]. Implementations must produce a fresh IV per call.
 */
interface SecretCipher {
    /** Ciphertext with the IV needed to decrypt it. Arrays are compared by content. */
    class Encrypted(val iv: ByteArray, val data: ByteArray) {
        override fun equals(other: Any?): Boolean =
            other is Encrypted && iv.contentEquals(other.iv) && data.contentEquals(other.data)

        override fun hashCode(): Int = 31 * iv.contentHashCode() + data.contentHashCode()

        override fun toString(): String = "Encrypted(iv=${iv.size}B, data=${data.size}B)"
    }

    fun encrypt(plain: ByteArray): Encrypted

    /** @throws java.security.GeneralSecurityException when the data was tampered with or the key is gone. */
    fun decrypt(encrypted: Encrypted): ByteArray

    /**
     * Deletes the key, so the next [encrypt] creates a new one and nothing encrypted before can be decrypted.
     * @throws java.io.IOException when the key store refuses the deletion.
     */
    fun destroyKey()
}
