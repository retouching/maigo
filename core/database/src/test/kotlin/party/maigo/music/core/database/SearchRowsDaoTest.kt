package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.TestRows.album
import party.maigo.music.core.database.TestRows.artist
import party.maigo.music.core.database.TestRows.server
import party.maigo.music.core.database.TestRows.track
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.HolderSearchRowsDao
import party.maigo.music.core.database.dao.SearchRowsDao
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

@RunWith(RobolectricTestRunner::class)
class SearchRowsDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: SearchRowsDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.searchRowsDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    private fun trackWrite(
        id: String,
        albumId: String? = "al1",
        starred: Long? = null,
        artists: List<String> = emptyList()
    ) = TrackWrite(
        track = track("a", id, starred).copy(albumId = albumId),
        artists = artists.mapIndexed { i, a -> TrackArtistEntity("a", id, a, "ARTIST", i) },
        genres = emptyList(),
        trackGenres = emptyList()
    )

    private fun albumWrite(id: String, starred: Long? = null, artists: List<String> = emptyList()) = AlbumWrite(
        album = album("a", id, starred),
        artists = artists.mapIndexed { i, a -> AlbumArtistEntity("a", id, a, "ALBUM_ARTIST", i) },
        genres = emptyList(),
        albumGenres = emptyList()
    )

    @Test
    fun `written rows and links are read back by id for their own server only`() = runTest {
        dao.write(
            "a",
            artists = listOf(artist("a", "ar1")),
            albums = listOf(albumWrite("al1", artists = listOf("ar1"))),
            tracks = listOf(trackWrite("t1", artists = listOf("ar1")), trackWrite("t2"))
        )

        val rows = dao.rows(
            "a",
            trackIds = listOf("t2", "t1", "missing"),
            albumIds = listOf("al1"),
            artistIds = listOf("ar1")
        )

        assertEquals(setOf("t1", "t2"), rows.tracks.map { it.id }.toSet())
        assertEquals(listOf("al1"), rows.albums.map { it.id })
        assertEquals(listOf("ar1"), rows.artists.map { it.id })
        assertEquals(listOf("ar1"), database.catalogDao().getTrackArtists("a").map { it.artistId })
        assertEquals(listOf("ar1"), database.catalogDao().getAlbumArtists("a").map { it.artistId })
        val other = dao.rows("b", listOf("t1"), listOf("al1"), listOf("ar1"))
        assertEquals(0, other.tracks.size + other.albums.size + other.artists.size)
    }

    @Test
    fun `a pending favorite survives a write that carries the old state`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1", starred = null)))
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 50)))
        database.catalogDao().upsertArtists(listOf(artist("a", "ar1", starred = 50)))
        database.outboxDao().toggle("a", StarKind.TRACK, "t1", now = 100)
        database.outboxDao().toggle("a", StarKind.ALBUM, "al1", now = 100)
        database.outboxDao().toggle("a", StarKind.ARTIST, "ar1", now = 100)

        dao.write(
            "a",
            artists = listOf(artist("a", "ar1", starred = 50)),
            albums = listOf(albumWrite("al1", starred = 50)),
            tracks = listOf(trackWrite("t1", starred = null))
        )

        val rows = dao.rows("a", listOf("t1"), listOf("al1"), listOf("ar1"))
        assertEquals(100L, rows.tracks.single().starredAt)
        assertNull(rows.albums.single().starredAt)
        assertNull(rows.artists.single().starredAt)
    }

    @Test
    fun `a write keeps the genre counters and the album a track already has`() = runTest {
        database.catalogDao().upsertGenres(listOf(GenreEntity("a", "Rock", albumCount = 7, songCount = 42)))
        database.catalogDao().upsertTracks(listOf(track("a", "t1").copy(albumId = "al7")))

        dao.write(
            "a",
            artists = emptyList(),
            albums = emptyList(),
            tracks = listOf(
                TrackWrite(
                    track("a", "t1").copy(albumId = null),
                    emptyList(),
                    listOf(GenreEntity("a", "Rock")),
                    listOf(TrackGenreEntity("a", "t1", "Rock"))
                )
            )
        )

        assertEquals(7, database.catalogDao().getGenres("a").single().albumCount)
        assertEquals(42, database.catalogDao().getGenres("a").single().songCount)
        assertEquals("al7", dao.rows("a", listOf("t1"), emptyList(), emptyList()).tracks.single().albumId)
    }

    @Test
    fun `more than a chunk of ids is read`() = runTest {
        val ids = (1..1_200).map { "t$it" }
        dao.write("a", emptyList(), emptyList(), ids.map { trackWrite(it) })

        assertEquals(1_200, dao.rows("a", ids, emptyList(), emptyList()).tracks.size)
    }

    @Test
    fun `the invalidation emits now and after a write`() = runTest {
        dao.observeInvalidation().test {
            awaitItem()
            dao.write("a", emptyList(), emptyList(), listOf(trackWrite("t1")))
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the holder delegate reaches the database and the flow follows a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-search-rows-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderSearchRowsDao(holder)
        holderDao.write("a", listOf(artist("a", "ar1")), listOf(albumWrite("al1")), listOf(trackWrite("t1")))
        assertEquals(1, holderDao.rows("a", listOf("t1"), listOf("al1"), listOf("ar1")).tracks.size)

        holderDao.observeInvalidation().test {
            awaitItem()
            holder.closeAndDeleteFiles()
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        holder.close()
        context.deleteDatabase(name)
    }
}
