package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.text.SearchNormalizer
import party.maigo.music.core.database.dao.SearchKind
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.migrations.MIGRATION_1_2
import party.maigo.music.core.database.migrations.MIGRATION_2_3
import party.maigo.music.core.database.search.SearchIndexCallback
import party.maigo.music.core.database.search.SearchLimits

/** Real FTS5 trigram queries on a SQLCipher database with `SearchIndexCallback`. Run on a device. */
class SearchOnDeviceTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "search-test.db"
    private var database: MaigoDatabase? = null
    private val key = ByteArray(32) { 7 }

    @get:Rule
    val migrationHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MaigoDatabase::class.java,
        emptyList(),
        SupportOpenHelperFactory(key)
    )

    @Before
    fun setUp() {
        System.loadLibrary("sqlcipher")
        context.deleteDatabase(dbName)
    }

    @After
    fun tearDown() {
        database?.close()
        context.deleteDatabase(dbName)
    }

    private fun open(withSearch: Boolean = true): MaigoDatabase {
        database?.close()
        val builder = Room.databaseBuilder(context, MaigoDatabase::class.java, dbName)
            .openHelperFactory(SupportOpenHelperFactory(key))
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
        if (withSearch) builder.addCallback(SearchIndexCallback(NoopLogger))
        return builder.build().also { database = it }
    }

    private fun server(id: String) = ServerEntity(id, "OPEN_SUBSONIC", id, "navidrome", "0.58.0", "1.16.1", true, 1L)

    private fun track(server: String, id: String, title: String, artist: String = "x", generation: Long = 1) =
        TrackEntity(
            serverId = server, id = id, albumId = null, title = title, titleNorm = SearchNormalizer.normalize(title),
            sortTitle = null, displayArtist = artist, displayArtistNorm = SearchNormalizer.normalize(artist),
            trackNumber = null, discNumber = null, year = null, genre = null, durationMs = 1000, bitRate = null,
            suffix = null, contentType = null, sizeBytes = null, playCount = 0, playedAt = null, starredAt = null,
            coverArtId = null, replayGainTrackDb = null, replayGainAlbumDb = null, replayGainTrackPeak = null,
            replayGainAlbumPeak = null, musicBrainzId = null, createdAt = null, fetchedAt = generation
        )

    private fun album(server: String, id: String, name: String) = AlbumEntity(
        serverId = server, id = id, name = name, nameNorm = SearchNormalizer.normalize(name), sortName = null,
        displayArtist = "x", displayArtistNorm = "x", year = null, genre = null, songCount = 1, durationMs = 1000,
        playCount = 0, playedAt = null, createdAt = null, starredAt = null, coverArtId = null, musicBrainzId = null,
        isCompilation = false, fetchedAt = 1
    )

    private fun artist(server: String, id: String, name: String) = ArtistEntity(
        serverId = server, id = id, name = name, nameNorm = SearchNormalizer.normalize(name), sortName = null,
        albumCount = 1, starredAt = null, coverArtId = null, musicBrainzId = null, roles = "albumartist",
        fetchedAt = 1
    )

    private suspend fun MaigoDatabase.seed() {
        serverDao().insert(server("a"))
        serverDao().insert(server("b"))
    }

    private fun ids(db: MaigoDatabase, query: String, server: String = "a", limit: Int = 20) =
        runBlocking { db.searchDao().search(server, query, limit) }.map { it.kind to it.id }

    @Test
    fun aKatakanaFragmentFindsTheFullTitle() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "孤独サイコ")))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "サイコ"))
    }

    @Test
    fun anUnaccentedQueryFindsAnAccentedName() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertArtists(listOf(artist("a", "r1", "Beyoncé")))
        assertEquals(listOf(SearchKind.ARTIST to "r1"), ids(db, "beyonce"))
    }

    @Test
    fun aFullWidthQueryFindsHalfWidthText() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "abc")))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "ＡＢＣ"))
    }

    @Test
    fun aTwoCharacterQueryFindsAPrefix() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "彗星ハネムーン"), track("a", "t2", "別の曲")))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "彗星"))
    }

    @Test
    fun aShortQueryFindsTheStartOfALaterWord() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "Mild Gnu"), track("a", "t2", "Other")))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "gn"))
    }

    @Test
    fun anExactNameRanksBeforeALongerOne() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "remix", "Mild Gnu Remix"), track("a", "exact", "Gnu")))
        db.catalogDao().upsertAlbums(listOf(album("a", "al", "Gnu Hits")))
        val hits = ids(db, "gnu")
        assertEquals(SearchKind.TRACK to "exact", hits.first())
        assertEquals(3, hits.size)
    }

    @Test
    fun ftsSyntaxInTheQueryIsPlainText() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "say \"hi\" now*"), track("a", "t2", "plain")))
        for (query in listOf("\"", "now*", "a OR b", "NEAR(a b)", "x:y", "(", "plain\" OR \"", "-", "^ab")) {
            assertTrue(query, ids(db, query).none { it.second == "t2" })
        }
        assertTrue(ids(db, "a OR b").isEmpty())
        assertTrue(ids(db, "NEAR(a b)").isEmpty())
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "\"hi\""))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "now*"))
        assertTrue(ids(db, "%").isEmpty())
    }

    @Test
    fun resultsStayInTheRequestedServer() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "ta", "Shared title"), track("b", "tb", "Shared title")))
        assertEquals(listOf(SearchKind.TRACK to "ta"), ids(db, "shared"))
        assertEquals(listOf(SearchKind.TRACK to "tb"), ids(db, "shared", server = "b"))
        assertEquals(listOf(SearchKind.TRACK to "ta"), ids(db, "sh", limit = 5))
    }

    @Test
    fun theLimitIsApplied() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks((1..5).map { track("a", "t$it", "Song $it") })
        assertEquals(2, ids(db, "song", limit = 2).size)
    }

    @Test
    fun theIndexFollowsUpserts() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "Alpha song"), track("a", "t2", "Beta song")))
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "Gamma song", generation = 2)))
        assertTrue(ids(db, "alpha").isEmpty())
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "gamma"))

        assertEquals(listOf(SearchKind.TRACK to "t2"), ids(db, "beta"))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "gamma"))

        db.openHelper.writableDatabase.execSQL("DELETE FROM servers WHERE id = 'a'")
        assertTrue(ids(db, "gamma").isEmpty())
    }

    @Test
    fun aClearedCatalogLeavesNothingToFindAndKeepsTheIndexConsistent() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "ta", "Shared title"), track("b", "tb", "Shared title")))
        db.catalogDao().upsertAlbums(listOf(album("a", "al", "Shared album"), album("b", "alb", "Shared album")))
        db.catalogDao().upsertArtists(listOf(artist("a", "ar", "Shared artist"), artist("b", "arb", "Shared artist")))
        assertEquals(3, ids(db, "shared").size)
        // The SQLCipher path of the used bytes: freed pages are reused and the file is never vacuumed. It is only
        // asserted not to grow: the FTS5 delete markers of the cleared rows can add index pages, so it may not drop.
        val storage = db.storageDao()
        db.catalogDao().upsertTracks((1..400).map { track("a", "bulk$it", "Bulk song number $it") })
        val full = storage.usedBytes()
        assertTrue(full > 0)

        db.storageDao().clearCatalog("a")
        assertTrue("used bytes must not grow: $full then ${storage.usedBytes()}", storage.usedBytes() <= full)

        assertTrue(ids(db, "shared").isEmpty())
        assertTrue(ids(db, "sh").isEmpty())
        assertEquals(
            listOf(SearchKind.TRACK to "tb", SearchKind.ALBUM to "alb", SearchKind.ARTIST to "arb").toSet(),
            ids(db, "shared", server = "b").toSet()
        )
        for (fts in listOf("tracks_fts", "albums_fts", "artists_fts")) {
            db.openHelper.writableDatabase.execSQL("INSERT INTO $fts($fts) VALUES('integrity-check')")
        }
        db.catalogDao().upsertTracks(listOf(track("a", "ta2", "Fresh shared")))
        assertEquals(listOf(SearchKind.TRACK to "ta2"), ids(db, "fresh"))
    }

    @Test
    fun theIndexStaysHealthyAfterTheMigrationTo3() = runBlocking {
        migrationHelper.createDatabase(dbName, 2).apply {
            execSQL(
                "INSERT INTO servers (id, type, name, server_type, server_version, api_version, open_subsonic, " +
                    "created_at) VALUES ('a', 'OPEN_SUBSONIC', 'a', 'navidrome', '0.58.0', '1.16.1', 1, 1)"
            )
            execSQL(
                "INSERT INTO tracks (server_id, id, title, title_norm, display_artist, display_artist_norm, " +
                    "duration_ms, play_count, fetched_at) " +
                    "VALUES ('a', 't1', 'Invented Song', 'invented song', 'x', 'x', 1000, 0, 1)"
            )
            // the version 2 app had built its index and triggers on open
            SearchIndexCallback(NoopLogger).onOpen(this)
            close()
        }

        val db = open()
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "invented"))
        db.catalogDao().upsertTracks(listOf(track("a", "t2", "Another Invention")))
        assertEquals(listOf(SearchKind.TRACK to "t2"), ids(db, "another"))
        db.serverDao().delete("a")
        assertTrue(ids(db, "invented").isEmpty())
    }

    @Test
    fun theIndexIsRebuiltWhenEmptyButRowsExist() = runBlocking {
        val plain = open(withSearch = false).apply { seed() }
        plain.catalogDao().upsertTracks(listOf(track("a", "t1", "Beyoncé")))
        plain.catalogDao().upsertArtists(listOf(artist("a", "r1", "孤独サイコ")))

        val db = open()
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "beyonce"))
        assertEquals(listOf(SearchKind.ARTIST to "r1"), ids(db, "サイコ"))

        // a further open keeps the index as it is, with no duplicate hit
        val again = open()
        assertEquals(1, ids(again, "beyonce").size)
    }

    @Test
    fun aTrackByAnExactArtistRanksAboveAnOtherMatchAndBelowANameMatch() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(
            listOf(
                track("a", "byArtist", "Unrelated", artist = "Mild Gnu"),
                track("a", "inTitle", "Gnu Song", artist = "Someone"),
                track("a", "other", "Title", artist = "The Gnus Band"),
                track("a", "exact", "Mild Gnu", artist = "Someone")
            )
        )
        val hits = ids(db, "mild gnu").map { it.second }
        assertEquals(listOf("exact", "byArtist"), hits)
        val gnu = ids(db, "gnu").map { it.second }
        assertEquals("inTitle", gnu.first())
        assertEquals(listOf("inTitle", "exact", "byArtist", "other").toSet(), gnu.toSet())
    }

    @Test
    fun tiesAreOrderedByKindThenId() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t2", "Same"), track("a", "t1", "Same")))
        db.catalogDao().upsertAlbums(listOf(album("a", "al", "Same")))
        db.catalogDao().upsertArtists(listOf(artist("a", "r", "Same")))
        val expected = listOf(
            SearchKind.ALBUM to "al",
            SearchKind.ARTIST to "r",
            SearchKind.TRACK to "t1",
            SearchKind.TRACK to "t2"
        )
        // trigram ranks differ by table (bm25), so only the equal-score tracks have a fixed relative order
        assertEquals(listOf("t1", "t2"), ids(db, "same").filter { it.first == SearchKind.TRACK }.map { it.second })
        assertEquals(expected, ids(db, "sa"))
    }

    @Test
    fun theShortPrefixSearchUsesTheNameIndex() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "Alpha")))
        val built = checkNotNull(
            party.maigo.music.core.database.search.SearchQueryBuilder.build("a", "al", 5)
        )
        val plan = db.openHelper.writableDatabase
            .query("EXPLAIN QUERY PLAN " + built.sql, built.args.toTypedArray())
            .use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(3)) } }
            .joinToString("\n")
        assertTrue(plan, plan.contains("index_tracks_server_id_title_norm_id"))
        assertTrue(plan, plan.contains("index_albums_server_id_name_norm_id"))
        assertTrue(plan, plan.contains("index_artists_server_id_name_norm_id"))
    }

    @Test
    fun albumsAndArtistsFollowUpsertsAndTheServerCascade() = runBlocking {
        val db = open().apply { seed() }
        val dao = db.catalogDao()
        dao.upsertAlbums(listOf(album("a", "al1", "Alpha album"), album("a", "al2", "Beta album")))
        dao.upsertArtists(listOf(artist("a", "r1", "Alpha artist"), artist("a", "r2", "Beta artist")))
        dao.upsertAlbums(listOf(album("a", "al1", "Gamma album").copy(fetchedAt = 2)))
        dao.upsertArtists(listOf(artist("a", "r1", "Gamma artist").copy(fetchedAt = 2)))
        assertTrue(ids(db, "alpha").isEmpty())
        assertEquals(setOf(SearchKind.ALBUM to "al1", SearchKind.ARTIST to "r1"), ids(db, "gamma").toSet())

        assertEquals(setOf(SearchKind.ALBUM to "al2", SearchKind.ARTIST to "r2"), ids(db, "beta").toSet())
        assertEquals(2, ids(db, "gamma").size)

        db.openHelper.writableDatabase.execSQL("DELETE FROM servers WHERE id = 'a'")
        assertTrue(ids(db, "gamma").isEmpty())
    }

    @Test
    fun anUpsertWithUnchangedNormsLeavesTheIndexIntact() = runBlocking {
        val db = open().apply { seed() }
        val original = track("a", "t1", "Stable title")
        db.catalogDao().upsertTracks(listOf(original))
        db.catalogDao().upsertTracks(listOf(original.copy(playCount = 9, starredAt = 5, fetchedAt = 2)))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "stable"))
        // a delete after the no-op update must remove exactly the entry that was indexed
        db.openHelper.writableDatabase.execSQL("DELETE FROM tracks WHERE id = 't1'")
        assertTrue(ids(db, "stable").isEmpty())
    }

    @Test
    fun deletingAfterARebuildRemovesTheRebuiltEntries() = runBlocking {
        val plain = open(withSearch = false).apply { seed() }
        plain.catalogDao().upsertTracks(listOf(track("a", "t1", "Rebuilt song"), track("a", "t2", "Other song")))
        val db = open()
        assertEquals(1, ids(db, "rebuilt").size)
        db.openHelper.writableDatabase.execSQL("DELETE FROM tracks WHERE id = 't1'")
        assertTrue(ids(db, "rebuilt").isEmpty())
        assertEquals(listOf(SearchKind.TRACK to "t2"), ids(db, "other"))
    }

    @Test
    fun aChangedIndexVersionRefillsTheNormsAndRebuildsTheIndex() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "Beyoncé")))
        db.catalogDao().upsertAlbums(listOf(album("a", "al1", "Ａlbum")))
        db.catalogDao().upsertArtists(listOf(artist("a", "r1", "Beyoncé")))
        val raw = db.openHelper.writableDatabase
        raw.execSQL("UPDATE tracks SET title_norm = 'old normalisation'")
        raw.execSQL("UPDATE albums SET name_norm = 'old normalisation'")
        raw.execSQL("UPDATE artists SET name_norm = 'old normalisation'")
        raw.execSQL("UPDATE search_index_meta SET version = 0")
        assertTrue(ids(db, "beyonce").isEmpty())

        val reopened = open()
        assertEquals(
            setOf(SearchKind.ARTIST to "r1", SearchKind.TRACK to "t1"),
            ids(reopened, "beyonce").toSet()
        )
        assertEquals(listOf(SearchKind.ALBUM to "al1"), ids(reopened, "album"))
        assertTrue(ids(reopened, "old normalisation").isEmpty())
    }

    @Test
    fun aPrefixOfOnlyTheHighestCodePointDoesNotBreakTheQuery() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "\uDBFF\uDFFFx"), track("a", "t2", "other")))
        assertEquals(listOf(SearchKind.TRACK to "t1"), ids(db, "\uDBFF\uDFFF"))
    }

    @Test
    fun aFailingIndexSetupLeavesTheDatabaseUsable() = runBlocking {
        val errors = mutableListOf<String>()
        val logger = object : AppLogger by NoopLogger {
            override fun error(tag: String, message: String, throwable: Throwable?) {
                errors += message
            }
        }
        database?.close()
        val blocker = object : RoomDatabase.Callback() {
            override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                // a foreign table where the tracks index should be created
                db.execSQL("CREATE TABLE IF NOT EXISTS tracks_fts (x TEXT)")
            }
        }
        val db = Room.databaseBuilder(context, MaigoDatabase::class.java, dbName)
            .openHelperFactory(SupportOpenHelperFactory(key))
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .addCallback(blocker)
            .addCallback(SearchIndexCallback(logger))
            .build()
        database = db
        db.seed()
        db.catalogDao().upsertTracks(listOf(track("a", "t1", "Still works")))
        db.catalogDao().upsertAlbums(listOf(album("a", "al1", "Still works")))
        assertEquals(1, db.catalogDao().getTracks("a").size)
        assertEquals(1, db.catalogDao().getAlbums("a").size)
        // the table that failed is reported once, with a fixed message; the healthy kinds still answer
        assertEquals(listOf("Search index setup failed for tracks"), errors)
        assertEquals(listOf(SearchKind.ALBUM to "al1"), ids(db, "still"))
    }

    @Test
    fun aKindIsNotStarvedByBetterRankedHitsOfAnother() = runBlocking {
        val db = open().apply { seed() }
        db.catalogDao().upsertTracks((1..150).map { track("a", "t$it", "Love song $it") } + track("a", "tx", "Love"))
        db.catalogDao().upsertArtists(listOf(artist("a", "ar1", "Lovesick Owls")))
        db.catalogDao().upsertAlbums(listOf(album("a", "al1", "Loveless")))

        val hits = db.searchDao().search("a", "love", SearchLimits(tracks = 20, albums = 10, artists = 10))

        assertEquals(20, hits.count { it.kind == SearchKind.TRACK })
        assertEquals(listOf("ar1"), hits.filter { it.kind == SearchKind.ARTIST }.map { it.id })
        assertEquals(listOf("al1"), hits.filter { it.kind == SearchKind.ALBUM }.map { it.id })
        assertEquals("tx", hits.first { it.kind == SearchKind.TRACK }.id)
    }
}

private object NoopLogger : AppLogger {
    override fun debug(tag: String, message: String) = Unit

    override fun info(tag: String, message: String) = Unit

    override fun warn(tag: String, message: String, throwable: Throwable?) = Unit

    override fun error(tag: String, message: String, throwable: Throwable?) = Unit
}
