package party.maigo.music.core.database

import android.content.Context
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
import party.maigo.music.core.database.dao.FavoritesDao
import party.maigo.music.core.database.dao.FavoritesTotals
import party.maigo.music.core.database.dao.HolderFavoritesDao
import party.maigo.music.core.database.dao.LinkedArtist
import party.maigo.music.core.database.dao.StarStateRow
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PageFetchEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackEntity
import party.maigo.music.core.database.entity.TrackGenreEntity

@RunWith(RobolectricTestRunner::class)
class FavoritesDaoTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: FavoritesDao

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.favoritesDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    private fun aw(row: AlbumEntity, vararg links: AlbumArtistEntity) =
        AlbumWrite(row, links.toList(), emptyList(), emptyList())

    private fun tw(row: TrackEntity, vararg links: TrackArtistEntity) =
        TrackWrite(row, links.toList(), emptyList(), emptyList())

    private suspend fun seedTracks() {
        database.catalogDao().upsertTracks(
            listOf(
                track("a", "t1", starred = 10).copy(titleNorm = "zebra", durationMs = 1_000),
                track("a", "t2", starred = 30).copy(titleNorm = "apple", durationMs = 2_000),
                track("a", "t3", starred = 30).copy(titleNorm = "mango", durationMs = 4_000),
                track("a", "t4", starred = null).copy(titleNorm = "aaa", durationMs = 8_000),
                track("b", "t9", starred = 50)
            )
        )
    }

    @Test
    fun `starred tracks come latest first, ties by id, without the unstarred ones or another server`() = runTest {
        seedTracks()

        assertEquals(listOf("t2", "t3", "t1"), dao.observeTracks("a", byName = false).first().map { it.id })
    }

    @Test
    fun `starred tracks sort by their normalized title`() = runTest {
        seedTracks()
        database.catalogDao().upsertTracks(listOf(track("a", "t0", starred = 5).copy(titleNorm = "apple")))

        assertEquals(listOf("t0", "t2", "t3", "t1"), dao.observeTracks("a", byName = true).first().map { it.id })
    }

    @Test
    fun `a track row carries what the list shows and its pending flag`() = runTest {
        database.catalogDao().upsertTracks(
            listOf(track("a", "t1", starred = 10).copy(coverArtId = "c1"), track("a", "t2", starred = 20))
        )
        database.outboxDao().enqueue("a", StarKind.TRACK, "t2", starred = true, currentStarredAt = null, now = 20)

        val rows = dao.observeTracks("a", byName = false).first()

        assertEquals(listOf("t2" to true, "t1" to false), rows.map { it.id to it.pending })
        val row = rows.last()
        assertEquals("Track t1", row.title)
        assertEquals("Artist", row.displayArtist)
        assertEquals("al", row.albumId)
        assertEquals(1000L, row.durationMs)
        assertEquals("c1", row.coverArtId)
        assertEquals(10L, row.starredAt)
    }

    @Test
    fun `a pending star of another kind or server does not flag a track`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "x", starred = 10)))
        database.outboxDao().enqueue("a", StarKind.ALBUM, "x", starred = true, currentStarredAt = null, now = 20)
        database.outboxDao().enqueue("b", StarKind.TRACK, "x", starred = true, currentStarredAt = null, now = 20)

        assertEquals(listOf(false), dao.observeTracks("a", byName = false).first().map { it.pending })
    }

    @Test
    fun `starred albums sort by date or name and carry their pending flag`() = runTest {
        database.catalogDao().upsertAlbums(
            listOf(
                album("a", "al1", starred = 10).copy(nameNorm = "b", year = 1999, coverArtId = "c"),
                album("a", "al2", starred = 20).copy(nameNorm = "a"),
                album("a", "al3", starred = null).copy(nameNorm = "0")
            )
        )
        database.outboxDao().enqueue("a", StarKind.ALBUM, "al1", starred = true, currentStarredAt = null, now = 5)

        assertEquals(listOf("al2", "al1"), dao.observeAlbums("a", byName = false).first().map { it.id })
        val byName = dao.observeAlbums("a", byName = true).first()
        assertEquals(listOf("al2", "al1"), byName.map { it.id })
        val first = byName.last()
        assertEquals("Album al1", first.name)
        assertEquals("Artist", first.displayArtist)
        assertEquals(1999, first.year)
        assertEquals("c", first.coverArtId)
        assertEquals(listOf(false, true), byName.map { it.pending })
    }

    @Test
    fun `starred artists sort by date or name and carry their pending flag`() = runTest {
        database.catalogDao().upsertArtists(
            listOf(
                artist("a", "ar1", starred = 30).copy(nameNorm = "z", albumCount = 4),
                artist("a", "ar2", starred = 20).copy(nameNorm = "a"),
                artist("a", "ar3", starred = null)
            )
        )
        database.outboxDao().enqueue("a", StarKind.ARTIST, "ar2", starred = true, currentStarredAt = null, now = 5)

        assertEquals(listOf("ar1", "ar2"), dao.observeArtists("a", byName = false).first().map { it.id })
        val byName = dao.observeArtists("a", byName = true).first()
        assertEquals(listOf("ar2", "ar1"), byName.map { it.id })
        assertEquals(listOf(true, false), byName.map { it.pending })
        assertEquals(4, byName.last().albumCount)
        assertEquals("Artist ar1", byName.last().name)
    }

    @Test
    fun `totals count the starred rows of one kind and add their durations`() = runTest {
        seedTracks()
        database.catalogDao().upsertAlbums(
            listOf(album("a", "al1", starred = 1).copy(durationMs = 60_000), album("a", "al2", starred = null))
        )
        database.catalogDao().upsertArtists(listOf(artist("a", "ar1", starred = 1), artist("a", "ar2", starred = 2)))

        assertEquals(FavoritesTotals(3, 7_000), dao.observeTotals("a", StarKind.TRACK).first())
        assertEquals(FavoritesTotals(1, 60_000), dao.observeTotals("a", StarKind.ALBUM).first())
        assertEquals(FavoritesTotals(2, 0), dao.observeTotals("a", StarKind.ARTIST).first())
        assertEquals(FavoritesTotals(0, 0), dao.observeTotals("b", StarKind.ALBUM).first())
    }

    @Test
    fun `the state of an item follows its star and its pending line`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1", starred = null)))

        dao.observeState("a", StarKind.TRACK, "t1").test {
            assertEquals(StarStateRow(starred = false, pending = false), awaitItem())
            database.outboxDao().starOptimistically("a", StarKind.TRACK, "t1", starred = true, now = 10)
            assertEquals(StarStateRow(starred = true, pending = true), awaitItem())
            database.outboxDao().deleteIfUnchanged("a", StarKind.TRACK, "t1", 10)
            assertEquals(StarStateRow(starred = true, pending = false), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `an item without a row shows the state its pending line wants`() = runTest {
        assertEquals(StarStateRow(false, false), dao.observeState("a", StarKind.ALBUM, "ghost").first())

        database.outboxDao().enqueue("a", StarKind.ALBUM, "ghost", starred = true, currentStarredAt = null, now = 3)

        assertEquals(StarStateRow(true, true), dao.observeState("a", StarKind.ALBUM, "ghost").first())
        assertEquals(StarStateRow(false, false), dao.observeState("a", StarKind.ARTIST, "ghost").first())
    }

    @Test
    fun `an unknown kind is refused`() {
        val failure = runCatching { dao.observeState("a", "playlist", "p1") }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
    }

    @Test
    fun `writing the starred items replaces the stars and stamps the favorites page`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "old", starred = 5), track("b", "other", starred = 5)))
        database.catalogDao().upsertAlbums(listOf(album("a", "oldAlbum", starred = 5)))
        database.catalogDao().upsertArtists(listOf(artist("a", "oldArtist", starred = 5)))

        dao.writeStarred(
            serverId = "a",
            artists = listOf(artist("a", "ar1", starred = 40)),
            albums = listOf(aw(album("a", "al1", starred = 30))),
            tracks = listOf(tw(track("a", "t1", starred = 20))),
            fetchedAt = 99
        )

        assertEquals(listOf("t1"), dao.observeTracks("a", byName = false).first().map { it.id })
        assertEquals(listOf("al1"), dao.observeAlbums("a", byName = false).first().map { it.id })
        assertEquals(listOf("ar1"), dao.observeArtists("a", byName = false).first().map { it.id })
        assertEquals(listOf("other"), dao.observeTracks("b", byName = false).first().map { it.id })
        assertNull(database.catalogDao().getTracks("a").single { it.id == "old" }.starredAt)
        assertEquals(
            PageFetchEntity("a", PageKey.FAVORITES, 99, 0, true),
            database.pageDao().fetch("a", PageKey.FAVORITES)
        )
    }

    @Test
    fun `a write that may be stale keeps the rows but leaves the page stale`() = runTest {
        dao.writeStarred("a", emptyList(), emptyList(), listOf(tw(track("a", "t1", starred = 1))), fetchedAt = 50)

        dao.writeStarred(
            serverId = "a",
            artists = emptyList(),
            albums = emptyList(),
            tracks = listOf(tw(track("a", "t2", starred = 2))),
            fetchedAt = 99,
            fresh = false
        )

        assertEquals(listOf("t2"), dao.observeTracks("a", byName = false).first().map { it.id })
        assertNull(database.pageDao().fetch("a", PageKey.FAVORITES))
    }

    @Test
    fun `writing the starred items keeps the pending stars and unstars`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1", starred = null), track("a", "t2", starred = 7)))
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = null)))
        database.catalogDao().upsertArtists(listOf(artist("a", "ar1", starred = 8)))
        val outbox = database.outboxDao()
        outbox.starOptimistically("a", StarKind.TRACK, "t1", starred = true, now = 50)
        outbox.starOptimistically("a", StarKind.TRACK, "t2", starred = false, now = 51)
        outbox.starOptimistically("a", StarKind.ALBUM, "al1", starred = true, now = 52)
        outbox.starOptimistically("a", StarKind.ARTIST, "ar1", starred = false, now = 53)

        // The server does not know the pending changes yet: it still has the old stars.
        dao.writeStarred(
            serverId = "a",
            artists = listOf(artist("a", "ar1", starred = 8)),
            albums = emptyList(),
            tracks = listOf(tw(track("a", "t2", starred = 7))),
            fetchedAt = 99
        )

        assertEquals(listOf("t1"), dao.observeTracks("a", byName = false).first().map { it.id })
        assertEquals(50L, dao.observeTracks("a", byName = false).first().single().starredAt)
        assertEquals(listOf("al1"), dao.observeAlbums("a", byName = false).first().map { it.id })
        assertEquals(emptyList<String>(), dao.observeArtists("a", byName = false).first().map { it.id })
    }

    @Test
    fun `a starred track lists its own artists in position order with their cached names`() = runTest {
        dao.writeStarred(
            serverId = "a",
            artists = listOf(artist("a", "ar1", starred = null)),
            albums = emptyList(),
            tracks = listOf(
                tw(
                    track("a", "t1", starred = 1),
                    TrackArtistEntity("a", "t1", "ar2", "ARTIST", 1),
                    TrackArtistEntity("a", "t1", "ar1", "ARTIST", 0),
                    TrackArtistEntity("a", "t1", "ar3", "ALBUM_ARTIST", 0)
                )
            ),
            fetchedAt = 9
        )

        assertEquals(
            listOf(LinkedArtist("ar1", "Artist ar1"), LinkedArtist("ar2", "")),
            dao.observeTracks("a", byName = false).first().single().artists
        )
    }

    @Test
    fun `a starred track with no link of its own takes the artists of its album`() = runTest {
        dao.writeStarred(
            serverId = "a",
            artists = emptyList(),
            albums = listOf(aw(album("a", "al", starred = 2), AlbumArtistEntity("a", "al", "ar9", "ALBUM_ARTIST", 0))),
            tracks = listOf(
                tw(track("a", "t1", starred = 1)),
                tw(track("a", "t2", starred = 1), TrackArtistEntity("a", "t2", "ar1", "ARTIST", 0))
            ),
            fetchedAt = 9
        )

        val byId = dao.observeTracks("a", byName = false).first().associate { it.id to it.artists.map { a -> a.id } }
        assertEquals(listOf("ar9"), byId["t1"])
        assertEquals(listOf("ar1"), byId["t2"])
        assertEquals("ar9", dao.observeAlbums("a", byName = false).first().single().artistId)
    }

    @Test
    fun `a new write replaces the links of the rows it writes and keeps the others`() = runTest {
        dao.writeStarred(
            serverId = "a",
            artists = emptyList(),
            albums = emptyList(),
            tracks = listOf(
                tw(track("a", "t1", starred = 1), TrackArtistEntity("a", "t1", "old", "ARTIST", 0)),
                tw(track("a", "t2", starred = 1))
            ),
            fetchedAt = 9
        )

        dao.writeStarred(
            serverId = "a",
            artists = emptyList(),
            albums = emptyList(),
            tracks = listOf(tw(track("a", "t1", starred = 1), TrackArtistEntity("a", "t1", "new", "ARTIST", 0))),
            fetchedAt = 10
        )

        assertEquals(
            listOf("new"),
            dao.observeTracks("a", byName = false).first().single().artists.map { it.id }
        )
    }

    @Test
    fun `a starred track sent without an album keeps the album it is stored with`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1", starred = null).copy(albumId = "al9")))

        dao.writeStarred(
            "a",
            emptyList(),
            emptyList(),
            listOf(tw(track("a", "t1", starred = 5).copy(albumId = null))),
            9
        )

        assertEquals("al9", dao.observeTracks("a", byName = false).first().single().albumId)
    }

    @Test
    fun `a favorites write keeps the genre counters and links the genres of its rows`() = runTest {
        database.catalogDao().upsertGenres(listOf(GenreEntity("a", "Rock", albumCount = 7, songCount = 42)))

        dao.writeStarred(
            serverId = "a",
            artists = emptyList(),
            albums = listOf(
                AlbumWrite(
                    album("a", "al1", starred = 1),
                    emptyList(),
                    listOf(GenreEntity("a", "Rock"), GenreEntity("a", "Jazz")),
                    listOf(AlbumGenreEntity("a", "al1", "Rock"))
                )
            ),
            tracks = listOf(
                TrackWrite(
                    track("a", "t1", starred = 1),
                    emptyList(),
                    listOf(GenreEntity("a", "Rock")),
                    listOf(TrackGenreEntity("a", "t1", "Rock"))
                )
            ),
            fetchedAt = 9
        )

        val genres = database.catalogDao().getGenres("a").associateBy { it.id }
        assertEquals(7, genres.getValue("Rock").albumCount)
        assertEquals(42, genres.getValue("Rock").songCount)
        assertEquals(0, genres.getValue("Jazz").albumCount)
        assertEquals(listOf("Rock"), database.catalogDao().getAlbumGenres("a").map { it.genreId })
        assertEquals(listOf("Rock"), database.catalogDao().getTrackGenres("a").map { it.genreId })
    }

    @Test
    fun `the favorites page is fetched once stamped, and not any more once its stamp goes`() = runTest {
        assertEquals(false, dao.observeFetched("a").first())

        dao.writeStarred("a", emptyList(), emptyList(), emptyList(), fetchedAt = 9)
        assertEquals(true, dao.observeFetched("a").first())
        assertEquals(false, dao.observeFetched("b").first())

        dao.writeStarred("a", emptyList(), emptyList(), emptyList(), fetchedAt = 10, fresh = false)
        assertEquals(false, dao.observeFetched("a").first())
    }

    @Test
    fun `an album without a link has no artist id`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1", starred = 1)))

        assertNull(dao.observeAlbums("a", byName = false).first().single().artistId)
    }

    @Test
    fun `deleting the server removes its favorites`() = runTest {
        seedTracks()

        database.serverDao().delete("a")

        assertEquals(emptyList<String>(), dao.observeTracks("a", byName = false).first().map { it.id })
        assertEquals(listOf("t9"), dao.observeTracks("b", byName = false).first().map { it.id })
    }

    @Test
    fun `the holder delegate reaches the database and flows follow a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-favorites-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderFavoritesDao(holder)
        holderDao.writeStarred(
            serverId = "a",
            artists = listOf(artist("a", "ar1", starred = 1)),
            albums = listOf(aw(album("a", "al1", starred = 1))),
            tracks = listOf(tw(track("a", "t1", starred = 1))),
            fetchedAt = 2
        )
        assertEquals(listOf("al1"), holderDao.observeAlbums("a", byName = true).first().map { it.id })
        assertEquals(listOf("ar1"), holderDao.observeArtists("a", byName = false).first().map { it.id })
        assertEquals(FavoritesTotals(1, 1000), holderDao.observeTotals("a", StarKind.TRACK).first())
        assertEquals(StarStateRow(true, false), holderDao.observeState("a", StarKind.TRACK, "t1").first())

        holderDao.observeTracks("a", byName = false).test {
            assertEquals(listOf("t1"), awaitItem().map { it.id })
            holder.closeAndDeleteFiles()
            assertEquals(emptyList<String>(), awaitItem().map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
        holder.close()
        context.deleteDatabase(name)
    }
}
