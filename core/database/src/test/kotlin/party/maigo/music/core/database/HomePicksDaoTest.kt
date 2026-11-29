package party.maigo.music.core.database

import androidx.room.Room
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.database.dao.HomeListWrite
import party.maigo.music.core.database.dao.HomePicksWrite
import party.maigo.music.core.database.dao.HomeStarredWrite
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity

/** The quick picks and the latest list of the home, in Room. */
@RunWith(RobolectricTestRunner::class)
class HomePicksDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: HomeDao
    private val noStar = HomeStarredWrite(emptyList(), emptyList(), emptyList())

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.homeDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    private fun server(id: String) = ServerEntity(id, "OPEN_SUBSONIC", id, "navidrome", "0.58.0", "1.16.1", true, 1L)

    private fun album(server: String, id: String) = AlbumEntity(
        serverId = server, id = id, name = "Album $id", nameNorm = "album $id", sortName = null,
        displayArtist = "Artist", displayArtistNorm = "artist", year = 2020, genre = null, songCount = 1,
        durationMs = 1000, playCount = 0, playedAt = null, createdAt = 1, starredAt = null, coverArtId = null,
        musicBrainzId = null, isCompilation = false, fetchedAt = 1
    )

    private fun trackWrite(server: String, id: String) = TrackWrite(
        TrackEntity(
            serverId = server, id = id, albumId = "al", title = "Track $id", titleNorm = "track $id", sortTitle = null,
            displayArtist = "Artist", displayArtistNorm = "artist", trackNumber = 1, discNumber = null, year = null,
            genre = null, durationMs = 1000, bitRate = 320, suffix = "mp3", contentType = "audio/mpeg",
            sizeBytes = 10, playCount = 0, playedAt = null, starredAt = null, coverArtId = null,
            replayGainTrackDb = null, replayGainAlbumDb = null, replayGainTrackPeak = null,
            replayGainAlbumPeak = null, musicBrainzId = null, createdAt = 1, fetchedAt = 1
        ),
        emptyList(),
        emptyList(),
        emptyList()
    )

    private fun withArtists(write: TrackWrite, vararg artistIds: String) = TrackWrite(
        write.track,
        artistIds.mapIndexed { index, id ->
            TrackArtistEntity(write.track.serverId, write.track.id, id, "ARTIST", index)
        },
        emptyList(),
        emptyList()
    )

    private fun picks(server: String, vararg ids: String) = HomePicksWrite(ids.map { trackWrite(server, it) })

    private suspend fun write(server: String, fetchedAt: Long, picks: HomePicksWrite?, fresh: Boolean = true) =
        dao.writeHome(server, fetchedAt, emptyList(), noStar, fresh = fresh, picks = picks)

    private suspend fun picksOf(server: String) = dao.snapshot(server, 10, 10).picks.map { it.id }

    @Test
    fun `picks are written and read back in position order, with the header stamped`() = runTest {
        write("a", 7, picks("a", "t3", "t1", "t2"))
        val snapshot = dao.snapshot("a", 10, 10)
        assertEquals(listOf("t3", "t1", "t2"), snapshot.picks.map { it.id })
        assertEquals(
            HomeListEntity("a", HomeListType.PICKS, 7),
            snapshot.lists.single {
                it.list == HomeListType.PICKS
            }
        )
    }

    @Test
    fun `the snapshot gives the artists of each pick in order with the known names, track artists only`() = runTest {
        val two = withArtists(trackWrite("a", "t1"), "ar-b", "ar-a")
        val none = trackWrite("a", "t2")
        val other = withArtists(trackWrite("b", "t1"), "ar-x")
        write("b", 7, HomePicksWrite(listOf(other)))
        write("a", 7, HomePicksWrite(listOf(two, none)))
        database.catalogDao().upsertArtists(listOf(TestRows.artist("a", "ar-a")))

        val artists = dao.snapshot("a", 10, 10).trackArtists
        assertEquals(listOf("t1"), artists.keys.toList())
        assertEquals(
            listOf("ar-b" to "", "ar-a" to "Artist ar-a"),
            artists.getValue("t1").map {
                it.artistId to it.name
            }
        )
    }

    @Test
    fun `a second write replaces the picks`() = runTest {
        write("a", 7, picks("a", "t1", "t2", "t3"))
        write("a", 8, picks("a", "t4", "t1"))
        assertEquals(listOf("t4", "t1"), picksOf("a"))
    }

    @Test
    fun `the read is cut at 25 picks`() = runTest {
        write("a", 7, picks("a", *(1..30).map { "t$it" }.toTypedArray()))
        assertEquals((1..25).map { "t$it" }, picksOf("a"))
    }

    @Test
    fun `a write without picks keeps the ones before, one with an empty list clears them`() = runTest {
        write("a", 7, picks("a", "t1"))
        write("a", 8, null)
        assertEquals(listOf("t1"), picksOf("a"))
        write("a", 9, picks("a"))
        assertTrue(picksOf("a").isEmpty())
    }

    @Test
    fun `picks are scoped by server and a stale write stamps the header 0`() = runTest {
        write("a", 7, picks("a", "t1"), fresh = false)
        write("b", 7, picks("b", "u1"))
        val snapshot = dao.snapshot("a", 10, 10)
        assertEquals(listOf("t1"), snapshot.picks.map { it.id })
        assertEquals(0L, snapshot.lists.single { it.list == HomeListType.PICKS }.fetchedAt)
        assertEquals(listOf("u1"), picksOf("b"))
    }

    @Test
    fun `the latest list is written and read back in position order`() = runTest {
        val albums = listOf("l2", "l1").map { AlbumWrite(album("a", it), emptyList(), emptyList(), emptyList()) }
        val entries = listOf("l2", "l1").mapIndexed { i, id -> HomeListEntryEntity("a", HomeListType.LATEST, i, id) }
        dao.writeHome("a", 3, listOf(HomeListWrite(HomeListType.LATEST, albums, entries)), noStar)
        assertEquals(listOf("l2", "l1"), dao.snapshot("a", 10, 10).latest.map { it.id })
    }

    @Test
    fun `a pick track keeps its row when its album drops it`() = runTest {
        val detail = database.detailDao()
        val albumRow = AlbumWrite(album("a", "al"), emptyList(), emptyList(), emptyList())
        detail.writeAlbum("a", albumRow, listOf(trackWrite("a", "t1"), trackWrite("a", "t2")), 1)
        write("a", 7, picks("a", "t1"))
        detail.writeAlbum("a", albumRow, listOf(trackWrite("a", "t2")), 2)
        assertEquals(listOf("t1"), picksOf("a"))
    }
}
