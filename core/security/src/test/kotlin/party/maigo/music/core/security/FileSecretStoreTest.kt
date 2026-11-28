package party.maigo.music.core.security

import java.io.File
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class FileSecretStoreTest {
    private val logger = RecordingLogger()
    private val cipher = FakeSecretCipher()
    private lateinit var file: File

    @Before
    fun setUp() {
        file = File(RuntimeEnvironment.getApplication().filesDir, "secrets.bin")
        file.delete()
    }

    @After
    fun tearDown() {
        file.delete()
    }

    private fun TestScope.store(c: SecretCipher = cipher) =
        FileSecretStore(file, c, TestDispatcherProvider(StandardTestDispatcher(testScheduler)), logger)

    private suspend fun assertFailsIo(block: suspend () -> Unit) {
        try {
            block()
        } catch (_: IOException) {
            return
        }
        fail("Expected an IOException")
    }

    @Test
    fun `write then read returns the value`() = runTest {
        val store = store()
        store.write("k", "secret".toByteArray())
        assertArrayEquals("secret".toByteArray(), store.read("k"))
    }

    @Test
    fun `read of a missing key returns null`() = runTest {
        assertNull(store().read("absent"))
    }

    @Test
    fun `delete removes the entry`() = runTest {
        val store = store()
        store.write("a", byteArrayOf(1))
        store.write("b", byteArrayOf(2))
        store.delete("a")
        assertNull(store.read("a"))
        assertArrayEquals(byteArrayOf(2), store.read("b"))
    }

    @Test
    fun `clear removes every entry, the file and its corrupt copy`() = runTest {
        val store = store()
        store.write("a", byteArrayOf(1))
        store.write("b", byteArrayOf(2))
        val corrupt = File(file.parentFile, "secrets.bin.corrupt").apply { writeBytes(byteArrayOf(9)) }

        store.clear()

        assertNull(store.read("a"))
        assertNull(store.read("b"))
        assertFalse(file.exists())
        assertFalse(corrupt.exists())
        store.write("c", byteArrayOf(3))
        assertArrayEquals(byteArrayOf(3), store().read("c"))
    }

    @Test
    fun `clear on an empty store deletes nothing but still destroys the key`() = runTest {
        store().clear()
        assertFalse(file.exists())
        assertEquals(1, cipher.destroyedKeys)
    }

    @Test
    fun `clear destroys the cipher key`() = runTest {
        val store = store()
        store.write("a", byteArrayOf(1))
        store.clear()
        assertEquals(1, cipher.destroyedKeys)
    }

    @Test
    fun `clear throws when a file cannot be deleted`() = runTest {
        val corrupt = File(file.parentFile, "secrets.bin.corrupt")
        corrupt.mkdirs()
        File(corrupt, "child").writeBytes(byteArrayOf(1))
        try {
            assertFailsIo { store().clear() }
        } finally {
            corrupt.deleteRecursively()
        }
    }

    @Test
    fun `values persist across instances`() = runTest {
        store().write("k", "v".toByteArray())
        assertArrayEquals("v".toByteArray(), store().read("k"))
    }

    @Test
    fun `same value written twice uses different IVs`() = runTest {
        val seen = mutableListOf<SecretCipher.Encrypted>()
        val spy = object : SecretCipher by cipher {
            override fun encrypt(plain: ByteArray) = cipher.encrypt(plain).also(seen::add)
        }
        val store = store(spy)
        store.write("k", "same".toByteArray())
        store.write("k", "same".toByteArray())
        assertEquals(2, seen.size)
        assertFalse(seen[0].iv.contentEquals(seen[1].iv))
        assertNotEquals(seen[0], seen[1])
    }

    @Test
    fun `deleting a missing key leaves the file untouched`() = runTest {
        val store = store()
        store.write("a", byteArrayOf(1))
        val before = file.readBytes()
        file.setLastModified(1_000_000_000L)
        store.delete("absent")
        assertArrayEquals(before, file.readBytes())
        assertEquals(1_000_000_000L, file.lastModified())
    }

    @Test
    fun `provider exception reads as null and warns`() = runTest {
        val failing = object : SecretCipher by cipher {
            override fun decrypt(encrypted: SecretCipher.Encrypted): ByteArray =
                throw java.security.ProviderException("keystore down")
        }
        store().write("k", byteArrayOf(1))
        assertNull(store(failing).read("k"))
        assertTrue(logger.entries.any { it.level == RecordingLogger.Level.WARN })
    }

    @Test
    fun `file does not contain the plaintext`() = runTest {
        store().write("k", "super-secret-value".toByteArray())
        val content = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse(content.contains("super-secret-value"))
    }

    @Test
    fun `tampered entry reads as null and logs a warning without the value`() = runTest {
        val store = store()
        store.write("k", "super-secret-value".toByteArray())
        val bytes = file.readBytes()
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        file.writeBytes(bytes)

        assertNull(store.read("k"))
        val warnings = logger.entries.filter { it.level == RecordingLogger.Level.WARN }
        assertEquals(1, warnings.size)
        assertFalse(warnings.single().message.contains("super-secret-value"))
    }

    @Test
    fun `truncated file reads as null, warns, is kept as corrupt and the store restarts empty`() = runTest {
        val garbage = byteArrayOf(0, 0, 0, 1, 0, 0, 0, 2, 1)
        file.writeBytes(garbage)
        val store = store()
        assertNull(store.read("k"))
        assertTrue(logger.entries.any { it.level == RecordingLogger.Level.WARN })
        val corrupt = File(file.parentFile, "secrets.bin.corrupt")
        assertArrayEquals(garbage, corrupt.readBytes())
        store.write("k", byteArrayOf(9))
        assertArrayEquals(byteArrayOf(9), store.read("k"))
        assertArrayEquals(garbage, corrupt.readBytes())
        corrupt.delete()
    }

    @Test
    fun `unsupported version is treated as corrupt`() = runTest {
        file.writeBytes(byteArrayOf(0, 0, 0, 99, 0, 0, 0, 0))
        val store = store()
        assertNull(store.read("k"))
        val corrupt = File(file.parentFile, "secrets.bin.corrupt")
        assertTrue(corrupt.exists())
        assertFalse(file.exists())
        corrupt.delete()
    }

    @Test
    fun `transient IO error propagates and does not wipe other entries`() = runTest {
        val store = store()
        store.write("a", byteArrayOf(1))
        val saved = File(file.parentFile, "secrets.saved")
        assertTrue(file.renameTo(saved))
        assertTrue(file.mkdir()) // a directory at the path makes the read fail with an IOException
        try {
            assertFailsIo { store.write("b", byteArrayOf(2)) }
            assertFailsIo { store.read("a") }
        } finally {
            file.delete()
            saved.renameTo(file)
        }
        assertArrayEquals(byteArrayOf(1), store.read("a"))
        assertNull(File(file.parentFile, "secrets.bin.corrupt").takeIf { it.exists() })
    }

    @Test
    fun `parallel writes on different keys are all kept`() = runTest {
        val store = store()
        (0 until 20).map { i -> launch { store.write("k$i", byteArrayOf(i.toByte())) } }.joinAll()
        for (i in 0 until 20) assertArrayEquals(byteArrayOf(i.toByte()), store.read("k$i"))
    }
}
