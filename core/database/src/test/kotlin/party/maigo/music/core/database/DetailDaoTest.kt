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
import party.maigo.music.core.database.dao.DetailDao
import party.maigo.music.core.database.dao.HolderDetailDao
import party.maigo.music.core.database.dao.LibraryRows
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.OutboxKey
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

@RunWith(RobolectricTestRunner::class)
class DetailDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: DetailDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.detailDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    private fun albumWrite(
        id: String,
        starred: Long? = null,
        artists: List<String> = emptyList(),
        genres: List<String> = emptyList()
    ) = AlbumWrite(
        album = album("a", id, starred),
        artists = artists.mapIndexed { i, a -> AlbumArtistEntity("a", id, a, "ALBUM_ARTIST", i) },
        genres = genres.map { GenreEntity("a", it) },
        albumGenres = genres.map { AlbumGenreEntity("a", id, it) }
    )

    @Suppress("LongParameterList") // a fixture with a default for each column the tests vary
    private fun trackWrite(
        id: String,
        albumId: String? = "al1",
        disc: Int? = null,
        number: Int? = 1,
        starred: Long? = null,
        artists: List<String> = emptyList(),
        genres: List<String> = emptyList()
    ) = TrackWrite(
        track = track("a", id, starred).copy(albumId = albumId, discNumber = disc, trackNumber = number),
        artists = artists.mapIndexed { i, a -> TrackArtistEntity("a", id, a, "ARTIST", i) },
        genres = genres.map { GenreEntity("a", it) },
        trackGenres = genres.map { TrackGenreEntity("a", id, it) }
    )

    @Test
    fun `nothing is read before the page was fetched, even with album and track rows from other pages`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1")))
        database.catalogDao().upsertTracks(listOf(track("a", "t1").copy(albumId = "al1")))

        assertNull(dao.albumSnapshot("a", "al1"))
        assertNull(dao.artistSnapshot("a", "ar1"))
        assertNull(dao.playlistSnapshot("a", "p1"))
    }

    @Test
    fun `an album is written and read with its tracks by disc, number then id, and their artists`() = runTest {
        dao.writeAlbum(
            serverId = "a",
            album = albumWrite("al1", artists = listOf("ar1")),
            tracks = listOf(
                trackWrite("t5", disc = 2, number = 1, artists = listOf("ar1")),
                trackWrite("t3", disc = null, number = 2),
                trackWrite("t2", disc = 1, number = 2, artists = listOf("ar2", "ar3")),
                trackWrite("t1", disc = 1, number = 1)
            ),
            fetchedAt = 100
        )

        val snapshot = assertNotNull(dao.albumSnapshot("a", "al1"))
        assertEquals("al1", snapshot.album.id)
        assertEquals(listOf("t1", "t2", "t3", "t5"), snapshot.tracks.map { it.id })
        assertEquals(
            listOf("t2" to "ar2", "t2" to "ar3", "t5" to "ar1"),
            snapshot.trackArtists.map { it.ownerId to it.artistId }
        )
        assertEquals(listOf("ar1"), snapshot.albumArtists.map { it.artistId })
        assertEquals(100L, database.pageDao().fetch("a", PageKey.album("al1"))?.fetchedAt)
    }

    @Test
    fun `a second write replaces the links and drops the tracks the album no longer has`() = runTest {
        dao.writeAlbum(
            "a",
            albumWrite("al1", artists = listOf("ar1")),
            listOf(trackWrite("t1", artists = listOf("ar1")), trackWrite("t2", number = 2)),
            fetchedAt = 100
        )
        database.catalogDao().upsertTracks(listOf(track("a", "other").copy(albumId = "al9")))

        dao.writeAlbum(
            "a",
            albumWrite("al1", artists = listOf("ar2")),
            listOf(trackWrite("t1", artists = listOf("ar2"))),
            fetchedAt = 200
        )

        val snapshot = assertNotNull(dao.albumSnapshot("a", "al1"))
        assertEquals(listOf("t1"), snapshot.tracks.map { it.id })
        assertEquals(listOf("ar2"), snapshot.trackArtists.map { it.artistId })
        assertEquals(listOf("ar2"), snapshot.albumArtists.map { it.artistId })
        assertEquals(listOf("other", "t1"), database.catalogDao().getTracks("a").map { it.id })
        assertEquals(listOf("t1"), database.catalogDao().getTrackArtists("a").map { it.ownerId }.distinct())
        assertEquals(200L, database.pageDao().fetch("a", PageKey.album("al1"))?.fetchedAt)
    }

    @Test
    fun `an album write keeps the genre counters`() = runTest {
        database.catalogDao().upsertGenres(listOf(GenreEntity("a", "Rock", albumCount = 7, songCount = 42)))

        dao.writeAlbum(
            "a",
            albumWrite("al1", genres = listOf("Rock", "Jazz")),
            listOf(trackWrite("t1", genres = listOf("Rock"))),
            fetchedAt = 100
        )

        assertEquals(
            listOf(GenreEntity("a", "Jazz", 0, 0), GenreEntity("a", "Rock", 7, 42)),
            database.catalogDao().getGenres("a")
        )
        assertEquals(listOf("Rock"), database.catalogDao().getTrackGenres("a").map { it.genreId })
    }

    @Test
    fun `a track dropped from the album keeps its row when a playlist or a star still needs it`() = runTest {
        dao.writeAlbum(
            "a",
            albumWrite("al1"),
            listOf(
                trackWrite("keep"),
                trackWrite("inPlaylist"),
                trackWrite("starred", starred = 5),
                trackWrite("gone")
            ),
            fetchedAt = 100
        )
        dao.writePlaylist("a", playlist("p1"), listOf(trackWrite("inPlaylist", albumId = "al1")), fetchedAt = 100)

        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("keep")), fetchedAt = 200)

        assertEquals(listOf("inPlaylist", "keep", "starred"), database.catalogDao().getTracks("a").map { it.id })
        assertEquals(listOf("keep"), assertNotNull(dao.albumSnapshot("a", "al1")).tracks.map { it.id })
        assertEquals(listOf("inPlaylist"), assertNotNull(dao.playlistSnapshot("a", "p1")).tracks.map { it.id })
        assertEquals(
            listOf(null, "al1", null),
            database.catalogDao().getTracks("a").map { it.albumId }
        )
    }

    @Test
    fun `a track dropped from the album keeps its row while a library track list holds it`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("listed"), trackWrite("gone")), fetchedAt = 100)
        database.libraryDao().writePage(
            serverId = "a",
            key = PageKey.library("tracks", "all"),
            rows = LibraryRows.Tracks(listOf(trackWrite("listed"))),
            position = 0,
            nextOffset = 1,
            endReached = true,
            fetchedAt = 100
        )
        // An album list key holding the same id does not keep a track.
        database.pageDao().replaceEntries("a", PageKey.library("albums", "newest"), listOf("gone"), 100, 1, true)

        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("other")), fetchedAt = 200)

        assertEquals(listOf("listed", "other"), database.catalogDao().getTracks("a").map { it.id })
        assertEquals(listOf(null, "al1"), database.catalogDao().getTracks("a").map { it.albumId })
    }

    @Test
    fun `an empty answer for an album that has songs keeps the cached tracks`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 100)

        dao.writeAlbum("a", albumWrite("al1"), emptyList(), fetchedAt = 200)

        assertEquals(listOf("t1"), assertNotNull(dao.albumSnapshot("a", "al1")).tracks.map { it.id })
        assertEquals(200L, database.pageDao().fetch("a", PageKey.album("al1"))?.fetchedAt)
    }

    @Test
    fun `an empty answer for an album without songs clears the tracks`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 100)
        val empty = albumWrite("al1")
        val noSongs = AlbumWrite(empty.album.copy(songCount = 0), empty.artists, empty.genres, empty.albumGenres)

        dao.writeAlbum("a", noSongs, emptyList(), fetchedAt = 200)

        assertEquals(emptyList<String>(), assertNotNull(dao.albumSnapshot("a", "al1")).tracks.map { it.id })
    }

    @Test
    fun `a large album rewrite deletes the tracks it dropped`() = runTest {
        val all = (1..1_200).map { trackWrite("t%04d".format(it), number = it, artists = listOf("ar1")) }
        dao.writeAlbum("a", albumWrite("al1"), all, fetchedAt = 100)

        dao.writeAlbum("a", albumWrite("al1"), all.filter { it.track.trackNumber!! % 2 == 0 }, fetchedAt = 200)

        assertEquals(600, assertNotNull(dao.albumSnapshot("a", "al1")).tracks.size)
        assertEquals(600, database.catalogDao().getTrackArtists("a").size)
    }

    @Test
    fun `a playlist entry without an album id keeps the album the track is known under`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 100)

        dao.writePlaylist("a", playlist("p1"), listOf(trackWrite("t1", albumId = null)), fetchedAt = 100)

        assertEquals(listOf("t1"), assertNotNull(dao.albumSnapshot("a", "al1")).tracks.map { it.id })
    }

    @Test
    fun `a pending star wins over the server's answer for the album and its tracks`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 5)))
        database.catalogDao().upsertTracks(listOf(track("a", "t1", starred = null).copy(albumId = "al1")))
        database.outboxDao().enqueue("a", StarKind.ALBUM, "al1", starred = false, currentStarredAt = 5, now = 20)
        database.outboxDao().enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 21)

        dao.writeAlbum(
            "a",
            albumWrite("al1", starred = 5),
            listOf(trackWrite("t1", starred = null)),
            fetchedAt = 100
        )

        val snapshot = assertNotNull(dao.albumSnapshot("a", "al1"))
        assertNull(snapshot.album.starredAt)
        assertEquals(21L, snapshot.tracks.single().starredAt)
    }

    @Test
    fun `a write that is not fresh stamps the page as stale but still readable`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 100, fresh = false)

        assertNotNull(dao.albumSnapshot("a", "al1"))
        assertEquals(0L, database.pageDao().fetch("a", PageKey.album("al1"))?.fetchedAt)
    }

    @Test
    fun `an artist is written with its albums by year descending then name, and the star pending wins`() = runTest {
        database.outboxDao().enqueue("a", StarKind.ARTIST, "ar1", starred = true, currentStarredAt = null, now = 30)
        database.catalogDao().upsertAlbums(listOf(album("a", "old")))

        dao.writeArtist(
            "a",
            artist("a", "ar1"),
            listOf(
                albumWrite("x", artists = listOf("ar1")).withYear(2020, "b"),
                albumWrite("y").withYear(2022, "z"),
                albumWrite("z").withYear(2020, "a"),
                albumWrite("n").withYear(null, "c")
            ),
            fetchedAt = 100
        )

        val snapshot = assertNotNull(dao.artistSnapshot("a", "ar1"))
        assertEquals(30L, snapshot.artist.starredAt)
        assertEquals(listOf("y", "z", "x", "n"), snapshot.albums.map { it.id })
        assertEquals(listOf("x", "y", "z", "n"), database.pageDao().entryIds("a", PageKey.artist("ar1")))
        assertEquals(100L, database.pageDao().fetch("a", PageKey.artist("ar1"))?.fetchedAt)
    }

    @Test
    fun `an artist rewrite drops the albums it no longer lists from the page`() = runTest {
        dao.writeArtist("a", artist("a", "ar1"), listOf(albumWrite("x"), albumWrite("y")), fetchedAt = 100)

        dao.writeArtist("a", artist("a", "ar1"), listOf(albumWrite("y")), fetchedAt = 200)

        assertEquals(listOf("y"), assertNotNull(dao.artistSnapshot("a", "ar1")).albums.map { it.id })
    }

    @Test
    fun `a playlist is written and read by position, a track twice included`() = runTest {
        dao.writePlaylist(
            "a",
            playlist("p1"),
            listOf(
                trackWrite("t2", albumId = "alB", artists = listOf("ar2")),
                trackWrite("t1", albumId = "alA"),
                trackWrite("t2", albumId = "alB", artists = listOf("ar2"))
            ),
            fetchedAt = 100
        )

        val snapshot = assertNotNull(dao.playlistSnapshot("a", "p1"))
        assertEquals(listOf("t2", "t1", "t2"), snapshot.tracks.map { it.id })
        assertEquals(listOf("t2" to "ar2"), snapshot.trackArtists.map { it.ownerId to it.artistId })
        assertEquals(100L, database.pageDao().fetch("a", PageKey.playlist("p1"))?.fetchedAt)
    }

    @Test
    fun `a playlist rewrite replaces its entries`() = runTest {
        dao.writePlaylist("a", playlist("p1"), listOf(trackWrite("t1"), trackWrite("t2")), fetchedAt = 100)

        dao.writePlaylist("a", playlist("p1"), listOf(trackWrite("t3")), fetchedAt = 200)

        assertEquals(listOf("t3"), assertNotNull(dao.playlistSnapshot("a", "p1")).tracks.map { it.id })
    }

    @Test
    fun `a playlist write applies a pending track star`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1", starred = null)))
        database.outboxDao().enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 40)

        dao.writePlaylist("a", playlist("p1"), listOf(trackWrite("t1")), fetchedAt = 100)

        assertEquals(40L, assertNotNull(dao.playlistSnapshot("a", "p1")).tracks.single().starredAt)
    }

    @Test
    fun `a page of another server is not read`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 100)

        assertNull(dao.albumSnapshot("b", "al1"))
    }

    @Test
    fun `the invalidation flow emits again after a write`() = runTest {
        dao.observeInvalidation().test {
            awaitItem()
            dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 100)
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a snapshot lists the pending favorites of its server`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1"), trackWrite("t2", number = 2)), fetchedAt = 100)
        database.outboxDao().enqueue("a", StarKind.ALBUM, "al1", starred = true, currentStarredAt = null, now = 20)
        database.outboxDao().enqueue("a", StarKind.TRACK, "t2", starred = true, currentStarredAt = null, now = 21)
        database.outboxDao().enqueue("b", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 22)

        val snapshot = assertNotNull(dao.albumSnapshot("a", "al1"))

        assertEquals(setOf(OutboxKey(StarKind.ALBUM, "al1"), OutboxKey(StarKind.TRACK, "t2")), snapshot.pending)
        dao.writeArtist("a", artist("a", "ar1"), listOf(albumWrite("al1")), fetchedAt = 100)
        dao.writePlaylist("a", playlist("p1"), listOf(trackWrite("t2")), fetchedAt = 100)
        assertEquals(snapshot.pending, assertNotNull(dao.artistSnapshot("a", "ar1")).pending)
        assertEquals(snapshot.pending, assertNotNull(dao.playlistSnapshot("a", "p1")).pending)
    }

    @Test
    fun `a snapshot names the track artists the cache knows`() = runTest {
        database.catalogDao().upsertArtists(listOf(artist("a", "ar1"), artist("b", "ar2")))
        dao.writeAlbum(
            "a",
            albumWrite("al1"),
            listOf(trackWrite("t1", artists = listOf("ar1", "ar2"))),
            fetchedAt = 100
        )
        dao.writePlaylist(
            "a",
            playlist("p1"),
            listOf(trackWrite("t1", artists = listOf("ar1", "ar2"))),
            fetchedAt = 100
        )

        assertEquals(mapOf("ar1" to "Artist ar1"), assertNotNull(dao.albumSnapshot("a", "al1")).artistNames)
        assertEquals(mapOf("ar1" to "Artist ar1"), assertNotNull(dao.playlistSnapshot("a", "p1")).artistNames)
    }

    @Test
    fun `the invalidation flow emits when a pending favorite is settled`() = runTest {
        dao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 100)
        database.outboxDao().enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 20)
        dao.observeInvalidation().test {
            awaitItem()
            database.outboxDao().deleteIfUnchanged("a", StarKind.TRACK, "t1", createdAt = 20)
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the holder delegate reaches the database and the flow follows a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-detail-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderDetailDao(holder)
        holderDao.writeAlbum("a", albumWrite("al1"), listOf(trackWrite("t1")), fetchedAt = 1)
        holderDao.writeArtist("a", artist("a", "ar1"), listOf(albumWrite("x")), fetchedAt = 1)
        holderDao.writePlaylist("a", playlist("p1"), listOf(trackWrite("t1")), fetchedAt = 1)
        assertEquals("al1", assertNotNull(holderDao.albumSnapshot("a", "al1")).album.id)
        assertEquals("ar1", assertNotNull(holderDao.artistSnapshot("a", "ar1")).artist.id)
        assertEquals("p1", assertNotNull(holderDao.playlistSnapshot("a", "p1")).playlist.id)

        holderDao.observeInvalidation().test {
            awaitItem()
            holder.closeAndDeleteFiles()
            awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
        holder.close()
        context.deleteDatabase(name)
    }

    private fun AlbumWrite.withYear(year: Int?, nameNorm: String) =
        AlbumWrite(album.copy(year = year, nameNorm = nameNorm), artists, genres, albumGenres)

    private fun playlist(id: String) = PlaylistEntity("a", id, "Playlist $id", "owner", false, 1, 1000, 1, null, 1)

    private fun <T : Any> assertNotNull(value: T?): T {
        org.junit.Assert.assertNotNull(value)
        return checkNotNull(value)
    }
}
