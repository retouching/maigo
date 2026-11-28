package party.maigo.music.core.security

import java.security.GeneralSecurityException
import java.security.KeyStore
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test

class KeystoreSecretCipherTest {
    private val cipher = KeystoreSecretCipher(TEST_ALIAS)

    @Before
    fun setUp() = deleteTestKey()

    @After
    fun tearDown() = deleteTestKey()

    private fun deleteTestKey() {
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(TEST_ALIAS)
    }

    @Test
    fun encryptThenDecryptReturnsPlaintext() {
        val plain = "p4ssw0rd".toByteArray()
        assertArrayEquals(plain, cipher.decrypt(cipher.encrypt(plain)))
    }

    @Test
    fun twoEncryptionsOfTheSameValueUseDifferentIvs() {
        val plain = "same".toByteArray()
        val first = cipher.encrypt(plain)
        val second = cipher.encrypt(plain)
        assertFalse(first.iv.contentEquals(second.iv))
    }

    @Test
    fun decryptAfterTheKeyIsDeletedThrowsGeneralSecurityException() {
        val encrypted = cipher.encrypt("gone".toByteArray())
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        keyStore.deleteEntry(TEST_ALIAS)
        try {
            assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(encrypted) }
        } finally {
            cipher.encrypt(byteArrayOf(0)) // recreate the key for later tests
        }
    }

    @Test
    fun destroyKeyMakesOldDataUnreadableAndTheNextEncryptionUsesANewKey() {
        val old = cipher.encrypt("old".toByteArray())

        cipher.destroyKey()

        assertFalse(KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.containsAlias(TEST_ALIAS))
        val plain = "new".toByteArray()
        assertArrayEquals(plain, cipher.decrypt(cipher.encrypt(plain)))
        assertThrows(GeneralSecurityException::class.java) { cipher.decrypt(old) }
    }

    @Test
    fun destroyKeyWithoutAKeyDoesNothing() {
        cipher.destroyKey()
        cipher.destroyKey()
    }

    private companion object {
        const val TEST_ALIAS = "maigo_secret_key_test"
    }
}
