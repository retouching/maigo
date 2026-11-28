package party.maigo.music.core.security

import java.security.GeneralSecurityException
import java.security.SecureRandom

/** Reversible, non-secure cipher for tests: XOR with the IV plus a trailing check byte. */
class FakeSecretCipher : SecretCipher {
    private val random = SecureRandom()

    override fun encrypt(plain: ByteArray): SecretCipher.Encrypted {
        val iv = ByteArray(IV_SIZE).also(random::nextBytes)
        val data = ByteArray(plain.size + 1) { i ->
            if (i < plain.size) (plain[i].toInt() xor iv[i % IV_SIZE].toInt()).toByte() else CHECK
        }
        return SecretCipher.Encrypted(iv, data)
    }

    override fun decrypt(encrypted: SecretCipher.Encrypted): ByteArray {
        val data = encrypted.data
        if (data.isEmpty() || data.last() != CHECK) throw GeneralSecurityException("tag mismatch")
        return ByteArray(data.size - 1) { i -> (data[i].toInt() xor encrypted.iv[i % IV_SIZE].toInt()).toByte() }
    }

    /** Number of [destroyKey] calls. */
    @Volatile
    var destroyedKeys = 0
        private set

    override fun destroyKey() {
        destroyedKeys++
    }

    private companion object {
        const val IV_SIZE = 12
        const val CHECK: Byte = 0x5A
    }
}
