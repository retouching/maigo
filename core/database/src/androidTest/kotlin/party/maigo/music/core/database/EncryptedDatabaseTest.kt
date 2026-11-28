package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.database.entity.ServerEntity

class EncryptedDatabaseTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "encrypted-test.db"
    private val file: File get() = context.getDatabasePath(dbName)
    private val store = MapSecretStore()
    private val logger = object : AppLogger {
        override fun debug(tag: String, message: String) = Unit

        override fun info(tag: String, message: String) = Unit

        override fun warn(tag: String, message: String, throwable: Throwable?) = Unit

        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }
    private val dispatchers = object : DispatcherProvider {
        override val io = Dispatchers.IO
        override val default = Dispatchers.Default
        override val main = Dispatchers.Main
        override val mainImmediate = Dispatchers.Main.immediate
    }

    private val entity = ServerEntity("s1", "OPEN_SUBSONIC", "Home", "navidrome", "0.55.0", "1.16.1", true, 1L)

    @Before
    fun setUp() = deleteFiles()

    @After
    fun tearDown() = deleteFiles()

    private fun deleteFiles() {
        context.deleteDatabase(dbName)
    }

    private fun openDatabase(): MaigoDatabase {
        val passphrase = DatabasePassphrase(store, file, logger)
        return Room.databaseBuilder(context, MaigoDatabase::class.java, dbName)
            .openHelperFactory(PassphraseOpenHelperFactory(passphrase, dispatchers))
            .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .build()
    }

    private fun writeThenClose() {
        val db = openDatabase()
        runBlocking { db.serverDao().insert(entity) }
        db.close()
    }

    @Test
    fun reopeningWithTheStoredPassphraseReadsTheData() {
        writeThenClose()
        val db = openDatabase()
        assertEquals(entity, runBlocking { db.serverDao().observeFirst().first() })
        db.close()
    }

    @Test
    fun openingWithAnotherKeyFails() {
        writeThenClose()
        System.loadLibrary("sqlcipher")
        val wrong = ByteArray(32) { 1 }
        assertThrows(Exception::class.java) {
            SQLiteDatabase.openDatabase(file.path, wrong, null, SQLiteDatabase.OPEN_READONLY, null, null).use {
                it.rawQuery("SELECT count(*) FROM servers", emptyArray()).close()
            }
        }
    }

    @Test
    fun theFileHeaderIsNotPlainSqlite() {
        writeThenClose()
        val header = file.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
        assertNotEquals("SQLite format 3\u0000", String(header, Charsets.ISO_8859_1))
    }

    @Test
    fun theDatabaseRunsInWalMode() {
        val db = openDatabase()
        val mode = db.openHelper.writableDatabase.query("PRAGMA journal_mode").use {
            it.moveToFirst()
            it.getString(0)
        }
        assertEquals("wal", mode.lowercase())
        db.close()
    }

    @Test
    fun aLostKeyWithAnExistingDatabaseIsNotRegenerated() {
        writeThenClose()
        runBlocking { store.delete(DatabasePassphrase.KEY) }
        val db = openDatabase()
        try {
            runBlocking { db.serverDao().observeFirst().first() }
            fail("Expected a lost key failure")
        } catch (_: DatabaseKeyLostException) {
            // expected
        }
        assertFalse(store.entries.containsKey(DatabasePassphrase.KEY))
        db.close()
    }
}

private class MapSecretStore : SecretStore {
    val entries = mutableMapOf<String, ByteArray>()

    override suspend fun read(key: String): ByteArray? = entries[key]?.copyOf()

    override suspend fun write(key: String, value: ByteArray) {
        entries[key] = value.copyOf()
    }

    override suspend fun delete(key: String) {
        entries.remove(key)
    }
}
