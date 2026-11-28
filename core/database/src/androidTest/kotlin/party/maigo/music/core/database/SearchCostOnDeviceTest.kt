package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.system.measureNanoTime
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.text.SearchNormalizer
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.search.SearchIndexCallback

/**
 * Measures what the index costs on a device: 5,000 tracks written in 500-row batches with and without the
 * triggers, a second pass over the same rows (the incremental sync case), and the `rebuild` at open time.
 * The figures go to the instrumentation output (`SearchCost:` lines); the assertions only check correctness.
 * Skipped unless the instrumentation argument `searchCost=true` is given.
 */
class SearchCostOnDeviceTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "search-cost-test.db"
    private var database: MaigoDatabase? = null

    @Before
    fun setUp() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("searchCost") == "true")
        System.loadLibrary("sqlcipher")
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(dbName)
    }

    private fun open(withSearch: Boolean): MaigoDatabase {
        database?.close()
        val builder = Room.databaseBuilder(context, MaigoDatabase::class.java, dbName)
            .openHelperFactory(SupportOpenHelperFactory(ByteArray(32) { 7 }))
        if (withSearch) builder.addCallback(SearchIndexCallback(Silent))
        return builder.build().also { database = it }
    }

    private fun track(id: Int, generation: Long): TrackEntity {
        val title = "Track $id ${if (id % 3 == 0) "孤独サイコ" else "Beyoncé"} remix $id"
        val artist = "Artist ${id % 400}"
        return TrackEntity(
            serverId = "s", id = "t$id", albumId = null, title = title, titleNorm = SearchNormalizer.normalize(title),
            sortTitle = null, displayArtist = artist, displayArtistNorm = SearchNormalizer.normalize(artist),
            trackNumber = null, discNumber = null, year = null, genre = null, durationMs = 1000, bitRate = null,
            suffix = null, contentType = null, sizeBytes = null, playCount = 0, playedAt = null, starredAt = null,
            coverArtId = null, replayGainTrackDb = null, replayGainAlbumDb = null, replayGainTrackPeak = null,
            replayGainAlbumPeak = null, musicBrainzId = null, createdAt = null, syncGeneration = generation
        )
    }

    private fun server() = ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L)

    private fun millis(nanos: Long) = nanos / NANOS_PER_MILLI

    private fun writeAll(db: MaigoDatabase, generation: Long, playCount: Int = 0): Long = measureNanoTime {
        runBlocking {
            (0 until TRACKS).chunked(BATCH).forEach { ids ->
                db.catalogDao().upsertTracks(ids.map { track(it, generation).copy(playCount = playCount) })
            }
        }
    }

    @Test
    fun measureTheIndexCost() = runBlocking {
        val plain = open(withSearch = false)
        plain.serverDao().insert(server())
        val plainInsert = writeAll(plain, 1)
        val plainRewrite = writeAll(plain, 2, playCount = 1)

        // the same rows already present: the open creates the index and rebuilds it
        val rebuildOpen = measureNanoTime {
            val db = open(withSearch = true)
            db.openHelper.writableDatabase
        }
        val indexed = checkNotNull(database)
        val firstHits = indexed.searchDao().search("s", "孤独サイコ", 50)
        assertEquals(50, firstHits.size)

        // a fresh database with the triggers in place from the start
        indexed.close()
        context.deleteDatabase(dbName)
        val withTriggers = open(withSearch = true)
        withTriggers.serverDao().insert(server())
        val triggerInsert = writeAll(withTriggers, 1)
        val triggerRewriteSame = writeAll(withTriggers, 2, playCount = 1)
        val searchTime = measureNanoTime { runBlocking { withTriggers.searchDao().search("s", "beyonce remix", 50) } }
        assertEquals(50, withTriggers.searchDao().search("s", "孤独サイコ", 50).size)

        println(
            "SearchCost: tracks=$TRACKS batch=$BATCH insertNoTriggers=${millis(plainInsert)}ms " +
                "rewriteNoTriggers=${millis(plainRewrite)}ms insertWithTriggers=${millis(triggerInsert)}ms " +
                "rewriteUnchangedNormsWithTriggers=${millis(triggerRewriteSame)}ms " +
                "openWithRebuild=${millis(rebuildOpen)}ms searchMatch=${millis(searchTime)}ms"
        )
    }

    private companion object {
        const val TRACKS = 5000
        const val BATCH = 500
        const val NANOS_PER_MILLI = 1_000_000L
    }
}

private object Silent : AppLogger {
    override fun debug(tag: String, message: String) = Unit

    override fun info(tag: String, message: String) = Unit

    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit

    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}
