package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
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
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.database.dao.HolderServerDao
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.entity.PinKind
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.migrations.MIGRATION_1_2
import party.maigo.music.core.database.migrations.MIGRATION_2_3
import party.maigo.music.core.model.DomainError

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

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MaigoDatabase::class.java,
        emptyList(),
        PassphraseOpenHelperFactory(DatabasePassphrase(store, file, logger), dispatchers)
    )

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
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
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
    fun aVersion1EncryptedDatabaseMigratesToVersion3AndKeepsItsServer() {
        migrationHelper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO servers (id, type, name, server_type, server_version, api_version, open_subsonic, " +
                    "created_at) VALUES ('s1', 'OPEN_SUBSONIC', 'Home', 'navidrome', '0.55.0', '1.16.1', 1, 1)"
            )
            close()
        }

        val db = openDatabase()
        runBlocking {
            assertEquals(entity, db.serverDao().observeFirst().first())
            db.catalogDao().upsertTracks(listOf(track()))
            assertEquals(1, db.catalogDao().observeCounts("s1").first().tracks)
        }
        db.close()
        val header = file.inputStream().use { input -> ByteArray(16).also { input.read(it) } }
        assertNotEquals("SQLite format 3\u0000", String(header, Charsets.ISO_8859_1))
    }

    @Test
    fun aVersion2EncryptedDatabaseMigratesToVersion3AndKeepsItsCatalog() {
        migrationHelper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO servers (id, type, name, server_type, server_version, api_version, open_subsonic, " +
                    "created_at) VALUES ('s1', 'OPEN_SUBSONIC', 'Home', 'navidrome', '0.55.0', '1.16.1', 1, 1)"
            )
            execSQL(
                "INSERT INTO tracks (server_id, id, title, title_norm, display_artist, display_artist_norm, " +
                    "duration_ms, play_count, starred_at, fetched_at) " +
                    "VALUES ('s1', 't1', 'Track', 'track', 'Artist', 'artist', 1000, 0, 5, 1)"
            )
            execSQL("INSERT INTO genres (server_id, id) VALUES ('s1', 'Jazz')")
            close()
        }

        val db = openDatabase()
        runBlocking {
            assertEquals(entity, db.serverDao().observeFirst().first())
            assertEquals(5L, db.catalogDao().getTracks("s1").single().starredAt)
            val genre = db.catalogDao().getGenres("s1").single()
            assertEquals(0, genre.albumCount)
            assertEquals(0, genre.songCount)
            db.pinDao().pin(PinEntity("s1", PinKind.ALBUM, "al1", "Album", null, null, 2))
            assertEquals(1, db.pinDao().observePins("s1").first().size)
            db.outboxDao().starOptimistically("s1", StarKind.TRACK, "t1", starred = false, now = 3)
            assertEquals(null, db.catalogDao().getTracks("s1").single().starredAt)
            assertEquals(1, db.outboxDao().count("s1").first())
        }
        db.close()
    }

    private fun track() = TrackEntity(
        serverId = "s1", id = "t1", albumId = null, title = "Track", titleNorm = "track", sortTitle = null,
        displayArtist = "Artist", displayArtistNorm = "artist", trackNumber = null, discNumber = null, year = null,
        genre = null, durationMs = 1000, bitRate = null, suffix = null, contentType = null, sizeBytes = null,
        playCount = 0, playedAt = null, starredAt = null, coverArtId = null, replayGainTrackDb = null,
        replayGainAlbumDb = null, replayGainTrackPeak = null, replayGainAlbumPeak = null, musicBrainzId = null,
        createdAt = null, fetchedAt = 1
    )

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

    @Test
    fun aFailedOpenIsRetriedWithTheSameRoomInstance() {
        writeThenClose()
        val saved = store.entries.getValue(DatabasePassphrase.KEY).copyOf()
        runBlocking { store.delete(DatabasePassphrase.KEY) }
        val db = openDatabase()
        assertThrows(DatabaseKeyLostException::class.java) {
            runBlocking { db.serverDao().observeFirst().first() }
        }

        runBlocking { store.write(DatabasePassphrase.KEY, saved) }

        assertEquals(entity, runBlocking { db.serverDao().observeFirst().first() })
        db.close()
    }

    @Test
    fun aResetAfterALostKeyOpensAFreshDatabaseInTheSameProcess() {
        writeThenClose()
        runBlocking { store.delete(DatabasePassphrase.KEY) }
        val holder = MaigoDatabaseHolder(file) { openDatabase() }
        val dao = HolderServerDao(holder)
        assertThrows(DatabaseKeyLostException::class.java) { runBlocking { dao.observeFirst().first() } }

        assertTrue(holder.closeAndDeleteFiles())
        runBlocking { store.clear() }

        assertEquals(null, runBlocking { dao.observeFirst().first() })
        runBlocking { dao.insert(entity) }
        assertEquals(entity, runBlocking { dao.observeFirst().first() })
        assertTrue(store.entries.containsKey(DatabasePassphrase.KEY))
        holder.close()
    }

    private fun failureOf(db: MaigoDatabase): Throwable {
        try {
            runBlocking { db.serverDao().observeFirst().first() }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            return e
        } finally {
            db.close()
        }
        fail("Expected the open to fail")
        error("unreachable")
    }

    @Test
    fun aWrongKeyIsReportedAsCorrupted() {
        writeThenClose()
        runBlocking { store.write(DatabasePassphrase.KEY, ByteArray(32) { 7 }) }
        assertEquals(DomainError.StorageCorrupted, failureOf(openDatabase()).toStorageError())
    }

    @Test
    fun aDamagedFileIsReportedAsCorrupted() {
        writeThenClose()
        context.deleteDatabase(dbName)
        file.writeBytes(ByteArray(8192) { (it % 251).toByte() })
        assertEquals(DomainError.StorageCorrupted, failureOf(openDatabase()).toStorageError())
    }

    @Test
    fun aLostKeyIsReportedAsKeyLost() {
        writeThenClose()
        runBlocking { store.delete(DatabasePassphrase.KEY) }
        assertEquals(DomainError.StorageKeyLost, failureOf(openDatabase()).toStorageError())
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

    override suspend fun clear() {
        entries.clear()
    }
}
