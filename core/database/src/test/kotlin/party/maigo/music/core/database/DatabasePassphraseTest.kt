package party.maigo.music.core.database

import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import party.maigo.music.core.testing.FakeSecretStore
import party.maigo.music.core.testing.RecordingLogger

class DatabasePassphraseTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val store = FakeSecretStore()
    private val logger = RecordingLogger()

    private fun passphrase(dbFile: File) = DatabasePassphrase(store, dbFile, logger)

    @Test
    fun `first launch generates a 32 byte key and stores it`() = runTest {
        val key = passphrase(File(folder.root, "absent.db")).obtain()
        assertEquals(32, key.size)
        assertArrayEquals(key, store.snapshot()[DatabasePassphrase.KEY])
    }

    @Test
    fun `the generated key is read back identical`() = runTest {
        val dbFile = File(folder.root, "absent.db")
        val first = passphrase(dbFile).obtain()
        val second = passphrase(dbFile).obtain()
        assertArrayEquals(first, second)
    }

    @Test
    fun `a stored key is used even when the database file exists`() = runTest {
        val dbFile = folder.newFile("maigo.db")
        store.write(DatabasePassphrase.KEY, ByteArray(32) { 7 })
        assertArrayEquals(ByteArray(32) { 7 }, passphrase(dbFile).obtain())
    }

    @Test
    fun `a missing key with an existing database is a lost key`() = runTest {
        val dbFile = folder.newFile("maigo.db")
        try {
            passphrase(dbFile).obtain()
            fail("Expected a lost key failure")
        } catch (_: DatabaseKeyLostException) {
            // expected
        }
        assertFalse(store.keys.contains(DatabasePassphrase.KEY))
        val errors = logger.entries.filter { it.level == RecordingLogger.Level.ERROR }
        assertEquals(1, errors.size)
        assertTrue(errors.single().message.isNotBlank())
    }
}
