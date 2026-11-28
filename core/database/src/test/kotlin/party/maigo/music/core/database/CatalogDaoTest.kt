package party.maigo.music.core.database

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.dao.CatalogDao
import party.maigo.music.core.database.dao.HolderCatalogDao
import party.maigo.music.core.database.dao.HolderPlaylistDao
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.PlaylistTrackEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.model.library.LibraryCounts

@RunWith(RobolectricTestRunner::class)
class CatalogDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: CatalogDao

    @Before
    fun setUp() = runTest {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = database.catalogDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    private fun server(id: String) = ServerEntity(id, "OPEN_SUBSONIC", id, "navidrome", "0.58.0", "1.16.1", true, 1L)

    private fun artist(server: String, id: String, fetchedAt: Long, starred: Long? = null) = ArtistEntity(
        serverId = server, id = id, name = "Artist $id", nameNorm = "artist $id", sortName = null, albumCount = 1,
        starredAt = starred, coverArtId = null, musicBrainzId = null, roles = "albumartist", fetchedAt = fetchedAt
    )

    private fun album(server: String, id: String, fetchedAt: Long, starred: Long? = null) = AlbumEntity(
        serverId = server, id = id, name = "Album $id", nameNorm = "album $id", sortName = null,
        displayArtist = "Artist", displayArtistNorm = "artist", year = 2020, genre = null, songCount = 1,
        durationMs = 1000, playCount = 0, playedAt = null, createdAt = 1, starredAt = starred, coverArtId = null,
        musicBrainzId = null, isCompilation = false, fetchedAt = fetchedAt
    )

    private fun track(server: String, id: String, fetchedAt: Long, starred: Long? = null) = TrackEntity(
        serverId = server, id = id, albumId = "al", title = "Track $id", titleNorm = "track $id", sortTitle = null,
        displayArtist = "Artist", displayArtistNorm = "artist", trackNumber = 1, discNumber = null, year = null,
        genre = null, durationMs = 1000, bitRate = 320, suffix = "mp3", contentType = "audio/mpeg", sizeBytes = 10,
        playCount = 0, playedAt = null, starredAt = starred, coverArtId = null, replayGainTrackDb = null,
        replayGainAlbumDb = null, replayGainTrackPeak = null, replayGainAlbumPeak = null, musicBrainzId = null,
        createdAt = 1, fetchedAt = fetchedAt
    )

    private fun trackArtist(server: String, owner: String, artist: String, position: Int = 0) =
        TrackArtistEntity(server, owner, artist, "artist", position)

    @Test
    fun `upserting the same batch twice leaves one row per id`() = runTest {
        val tracks = listOf(track("a", "t1", 1), track("a", "t2", 1))
        dao.upsertTracks(tracks)
        dao.upsertTracks(tracks)
        dao.upsertArtists(listOf(artist("a", "r1", 1)))
        dao.upsertArtists(listOf(artist("a", "r1", 1)))
        dao.upsertAlbums(listOf(album("a", "al1", 1)))
        dao.upsertAlbums(listOf(album("a", "al1", 1)))

        assertEquals(tracks, dao.getTracks("a"))
        assertEquals(1, dao.getArtists("a").size)
        assertEquals(1, dao.getAlbums("a").size)
    }

    @Test
    fun `upserting an existing id updates its row and its fetch time`() = runTest {
        dao.upsertTracks(listOf(track("a", "t1", 1)))
        dao.upsertTracks(listOf(track("a", "t1", 2).copy(title = "New")))

        val rows = dao.getTracks("a")
        assertEquals(1, rows.size)
        assertEquals("New", rows.single().title)
        assertEquals(2L, rows.single().fetchedAt)
    }

    @Test
    fun `the same id on two servers stays two rows`() = runTest {
        dao.upsertTracks(listOf(track("a", "t1", 1), track("b", "t1", 1)))

        assertEquals(1, dao.getTracks("a").size)
        assertEquals(1, dao.getTracks("b").size)
    }

    @Test
    fun `replacing track links rewrites only the given owners`() = runTest {
        dao.replaceTrackLinks(
            "a",
            listOf("t1", "t2"),
            listOf(trackArtist("a", "t1", "r1"), trackArtist("a", "t1", "r2", 1), trackArtist("a", "t2", "r1")),
            listOf(TrackGenreEntity("a", "t1", "Rock"))
        )
        dao.replaceTrackLinks("a", listOf("t1"), listOf(trackArtist("a", "t1", "r3")), emptyList())

        assertEquals(
            listOf(trackArtist("a", "t1", "r3"), trackArtist("a", "t2", "r1")),
            dao.getTrackArtists("a")
        )
        assertTrue(dao.getTrackGenres("a").isEmpty())
    }

    @Test
    fun `replacing album links rewrites artists and genres`() = runTest {
        dao.replaceAlbumLinks(
            "a",
            listOf("al1"),
            listOf(AlbumArtistEntity("a", "al1", "r1", "album_artist", 0)),
            listOf(AlbumGenreEntity("a", "al1", "Rock"))
        )
        dao.replaceAlbumLinks("a", listOf("al1"), emptyList(), listOf(AlbumGenreEntity("a", "al1", "Jazz")))

        assertTrue(dao.getAlbumArtists("a").isEmpty())
        assertEquals(listOf(AlbumGenreEntity("a", "al1", "Jazz")), dao.getAlbumGenres("a"))
    }

    @Test
    fun `deleting a server removes its whole catalog`() = runTest {
        dao.upsertTracks(listOf(track("a", "t1", 1), track("b", "t1", 1)))
        dao.upsertAlbums(listOf(album("a", "al1", 1)))
        dao.upsertArtists(listOf(artist("a", "r1", 1)))
        dao.upsertGenres(listOf(GenreEntity("a", "Rock")))
        dao.replaceTrackLinks(
            "a",
            listOf("t1"),
            listOf(trackArtist("a", "t1", "r1")),
            listOf(TrackGenreEntity("a", "t1", "Rock"))
        )
        database.playlistDao().replacePlaylist(playlist("a", "p1"), listOf(PlaylistTrackEntity("a", "p1", 0, "t1")))

        database.openHelper.writableDatabase.execSQL("DELETE FROM servers WHERE id = 'a'")

        assertTrue(dao.getTracks("a").isEmpty())
        assertTrue(dao.getAlbums("a").isEmpty())
        assertTrue(dao.getArtists("a").isEmpty())
        assertTrue(dao.getGenres("a").isEmpty())
        assertTrue(dao.getTrackArtists("a").isEmpty())
        assertTrue(dao.getTrackGenres("a").isEmpty())
        assertTrue(database.playlistDao().getPlaylists("a").isEmpty())
        assertTrue(database.playlistDao().getTracks("a", "p1").isEmpty())
        assertEquals(1, dao.getTracks("b").size)
    }

    @Test
    fun `counts follow the writes and sum the favorites`() = runTest {
        dao.observeCounts("a").test {
            assertEquals(LibraryCounts(), awaitItem())
            dao.upsertArtists(listOf(artist("a", "r1", 1, starred = 9), artist("a", "r2", 1)))
            dao.upsertAlbums(listOf(album("a", "al1", 1, starred = 9)))
            dao.upsertTracks(listOf(track("a", "t1", 1, starred = 9), track("a", "t2", 1), track("b", "t9", 1)))
            database.playlistDao().upsertPlaylists(listOf(playlist("a", "p1")))
            var latest = awaitItem()
            while (latest != LibraryCounts(artists = 2, albums = 1, tracks = 2, playlists = 1, favorites = 3)) {
                latest = awaitItem()
            }
            assertEquals(LibraryCounts(2, 1, 2, 1, 3), latest)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the holder delegate exposes counts across a database rebuild`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "holder-catalog-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderCatalogDao(holder)
        holderDao.upsertTracks(listOf(track("a", "t1", 1)))
        holderDao.observeCounts("a").test {
            assertEquals(1, awaitItem().tracks)
            holder.closeAndDeleteFiles()
            assertEquals(0, awaitItem().tracks)
            cancelAndIgnoreRemainingEvents()
        }
        holder.close()
    }

    private fun playlist(server: String, id: String) = PlaylistEntity(
        serverId = server, id = id, name = "Playlist $id", ownerName = "owner", isPublic = false, songCount = 2,
        durationMs = 5000, changedAt = 3, coverArtId = null, fetchedAt = 1
    )

    @Test
    fun `playlists replace their entries and delete the missing ones`() = runTest {
        val playlists = database.playlistDao()
        playlists.replacePlaylist(
            playlist("a", "p1"),
            listOf(PlaylistTrackEntity("a", "p1", 0, "t1"), PlaylistTrackEntity("a", "p1", 1, "t2"))
        )
        playlists.replacePlaylist(playlist("a", "p2"), listOf(PlaylistTrackEntity("a", "p2", 0, "t1")))
        playlists.replacePlaylist(playlist("b", "p1"), listOf(PlaylistTrackEntity("b", "p1", 0, "t1")))
        playlists.replacePlaylist(playlist("a", "p1"), listOf(PlaylistTrackEntity("a", "p1", 0, "t3")))

        assertEquals(listOf("t3"), playlists.getTracks("a", "p1").map { it.trackId })

        playlists.deleteMissing("a", listOf("p1"))

        assertEquals(listOf("p1"), playlists.getPlaylists("a").map { it.id })
        assertTrue(playlists.getTracks("a", "p2").isEmpty())
        assertEquals(1, playlists.getPlaylists("b").size)
        assertEquals(1, playlists.getTracks("b", "p1").size)

        playlists.deleteMissing("a", emptyList())
        assertTrue(playlists.getPlaylists("a").isEmpty())
    }

    @Test
    fun `holder playlist delegate reaches the database`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "holder-delegates-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))

        val playlists = HolderPlaylistDao(holder)
        playlists.replacePlaylist(playlist("a", "p1"), listOf(PlaylistTrackEntity("a", "p1", 0, "t1")))

        assertEquals(1, playlists.getTracks("a", "p1").size)
        holder.close()
    }
}
