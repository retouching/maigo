package party.maigo.music.core.database

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.HolderHomeDao
import party.maigo.music.core.database.dao.HomeBrowseWrite
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.database.dao.HomeListWrite
import party.maigo.music.core.database.dao.HomeStarredWrite
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.ArtistEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.HomeListEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackEntity

@RunWith(RobolectricTestRunner::class)
class HomeDaoTest {
    private companion object {
        const val SETTLE_MILLIS = 300L
        const val PLAYLISTS = 10
    }

    private lateinit var database: MaigoDatabase
    private lateinit var dao: HomeDao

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

    private fun album(server: String, id: String, starred: Long? = null) = AlbumEntity(
        serverId = server, id = id, name = "Album $id", nameNorm = "album $id", sortName = null,
        displayArtist = "Artist", displayArtistNorm = "artist", year = 2020, genre = null, songCount = 1,
        durationMs = 1000, playCount = 0, playedAt = null, createdAt = 1, starredAt = starred, coverArtId = null,
        musicBrainzId = null, isCompilation = false, fetchedAt = 1
    )

    private fun albumWrite(server: String, id: String, starred: Long? = null) =
        AlbumWrite(album(server, id, starred), emptyList(), emptyList(), emptyList())

    private fun trackWrite(server: String, id: String, starred: Long? = null) =
        TrackWrite(track(server, id, starred), emptyList(), emptyList(), emptyList())

    private fun artist(server: String, id: String, starred: Long? = null) = ArtistEntity(
        serverId = server, id = id, name = "Artist $id", nameNorm = "artist $id", sortName = null, albumCount = 1,
        starredAt = starred, coverArtId = null, musicBrainzId = null, roles = "albumartist", fetchedAt = 1
    )

    private fun track(server: String, id: String, starred: Long? = null) = TrackEntity(
        serverId = server, id = id, albumId = "al", title = "Track $id", titleNorm = "track $id", sortTitle = null,
        displayArtist = "Artist", displayArtistNorm = "artist", trackNumber = 1, discNumber = null, year = null,
        genre = null, durationMs = 1000, bitRate = 320, suffix = "mp3", contentType = "audio/mpeg", sizeBytes = 10,
        playCount = 0, playedAt = null, starredAt = starred, coverArtId = null, replayGainTrackDb = null,
        replayGainAlbumDb = null, replayGainTrackPeak = null, replayGainAlbumPeak = null, musicBrainzId = null,
        createdAt = 1, fetchedAt = 1
    )

    private fun playlist(server: String, id: String, changedAt: Long?) = PlaylistEntity(
        serverId = server, id = id, name = "Playlist $id", ownerName = null, isPublic = false, songCount = 2,
        durationMs = 5000, changedAt = changedAt, coverArtId = null, fetchedAt = 1
    )

    private fun entries(server: String, list: String, vararg ids: String) =
        ids.mapIndexed { index, id -> HomeListEntryEntity(server, list, index, id) }

    private suspend fun replace(server: String, list: String, fetchedAt: Long, vararg ids: String) =
        dao.replaceList(server, list, fetchedAt, ids.map { albumWrite(server, it) }, entries(server, list, *ids))

    private suspend fun app.cash.turbine.ReceiveTurbine<Unit>.expectOneInvalidation() {
        awaitItem()
        Thread.sleep(SETTLE_MILLIS)
        expectNoEvents()
    }

    @Test
    fun `one writeHome gives exactly one invalidation after the initial one`() = runTest {
        dao.observeHomeInvalidation("a").test {
            expectOneInvalidation()
            dao.writeHome(
                serverId = "a",
                fetchedAt = 5,
                lists = listOf(
                    HomeListWrite(
                        HomeListType.RECENT,
                        listOf(albumWrite("a", "x1")),
                        entries("a", HomeListType.RECENT, "x1")
                    )
                ),
                playlists = listOf(playlist("a", "p1", 1)),
                starred = HomeStarredWrite(listOf(artist("a", "r1", 7)), emptyList(), listOf(trackWrite("a", "t1", 7)))
            )
            expectOneInvalidation()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a change of each of the five tables invalidates`() = runTest {
        replace("a", HomeListType.RECENT, 1, "x1")
        // A Room transaction makes the tracker check the triggers raw SQL has fired.
        val raw = database.openHelper.writableDatabase
        fun sql(statement: String) = database.runInTransaction { raw.execSQL(statement) }
        val noStar = HomeStarredWrite(emptyList(), emptyList(), emptyList())
        dao.observeHomeInvalidation("a").test {
            expectOneInvalidation()
            sql("UPDATE home_lists SET fetched_at = 9")
            expectOneInvalidation()
            sql("DELETE FROM home_list_entries")
            expectOneInvalidation()
            sql("UPDATE albums SET name = 'Other'")
            expectOneInvalidation()
            dao.writeHome("a", 5, emptyList(), listOf(playlist("a", "p1", 1)), noStar)
            expectOneInvalidation()
            database.catalogDao().upsertTracks(listOf(track("a", "t1")))
            expectOneInvalidation()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a list is read back in position order, not id order`() = runTest {
        replace("a", HomeListType.RECENT, 10, "z", "m", "a1")

        assertEquals(listOf("z", "m", "a1"), dao.snapshot("a", 10, PLAYLISTS).recent.map { it.id })
    }

    @Test
    fun `the limit keeps the first positions`() = runTest {
        replace("a", HomeListType.RECENT, 10, "x1", "x2", "x3")

        assertEquals(listOf("x1", "x2"), dao.snapshot("a", 2, PLAYLISTS).recent.map { it.id })
    }

    @Test
    fun `listLimit reads more entries than rowSize and defaults to rowSize`() = runTest {
        replace("a", HomeListType.RECENT, 10, "x1", "x2", "x3")

        assertEquals(listOf("x1", "x2", "x3"), dao.snapshot("a", 2, PLAYLISTS, listLimit = 3).recent.map { it.id })
        assertEquals(listOf("x1", "x2"), dao.snapshot("a", 2, PLAYLISTS).recent.map { it.id })
    }

    @Test
    fun `replacing a list drops the old entries and updates its fetch time`() = runTest {
        replace("a", HomeListType.RECENT, 10, "x1", "x2", "x3")
        replace("a", HomeListType.RECENT, 20, "x3", "x4")

        assertEquals(listOf("x3", "x4"), dao.snapshot("a", 10, PLAYLISTS).recent.map { it.id })
        dao.observeLists("a").test {
            assertEquals(listOf(HomeListEntity("a", HomeListType.RECENT, 20)), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `replacing one list leaves the other lists alone`() = runTest {
        replace("a", HomeListType.RECENT, 10, "x1")
        replace("a", HomeListType.NEWEST, 11, "n1", "n2")
        replace("a", HomeListType.RECENT, 12, "x2")

        assertEquals(listOf("n1", "n2"), dao.snapshot("a", 10, PLAYLISTS).newest.map { it.id })
        dao.observeLists("a").test {
            assertEquals(
                listOf(HomeListEntity("a", HomeListType.NEWEST, 11), HomeListEntity("a", HomeListType.RECENT, 12)),
                awaitItem().sortedBy { it.list }
            )
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `servers are isolated`() = runTest {
        replace("a", HomeListType.RECENT, 10, "x1")
        replace("b", HomeListType.RECENT, 11, "y1", "y2")

        assertEquals(listOf("x1"), dao.snapshot("a", 10, PLAYLISTS).recent.map { it.id })
        dao.observeLists("b").test {
            assertEquals(listOf(HomeListEntity("b", HomeListType.RECENT, 11)), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `deleting a server removes its lists and entries`() = runTest {
        replace("a", HomeListType.RECENT, 10, "x1")
        replace("b", HomeListType.RECENT, 10, "y1")

        database.openHelper.writableDatabase.execSQL("DELETE FROM servers WHERE id = 'a'")

        dao.observeLists("a").test {
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf("y1"), dao.snapshot("b", 10, PLAYLISTS).recent.map { it.id })
        val remaining = database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM home_list_entries").use {
            it.moveToFirst()
            it.getInt(0)
        }
        assertEquals(1, remaining)
    }

    @Test
    fun `recent playlists are sorted by change time then id and limited`() = runTest {
        dao.writeHome(
            serverId = "a",
            fetchedAt = 5,
            lists = emptyList(),
            playlists = listOf(
                playlist("a", "p2", 10),
                playlist("a", "p1", 10),
                playlist("a", "p3", 30),
                playlist("a", "p0", null)
            ),
            starred = HomeStarredWrite(emptyList(), emptyList(), emptyList())
        )

        assertEquals(listOf("p3", "p1", "p2"), dao.snapshot("a", 10, 3).playlists.map { it.id })
    }

    @Test
    fun `writeHome writes lists, playlists and favorites in one go`() = runTest {
        dao.writeHome(
            serverId = "a",
            fetchedAt = 5,
            lists = listOf(
                HomeListWrite(
                    HomeListType.RECENT,
                    listOf(albumWrite("a", "x1")),
                    entries("a", HomeListType.RECENT, "x1")
                )
            ),
            playlists = listOf(playlist("a", "p1", 1)),
            starred = HomeStarredWrite(
                artists = listOf(artist("a", "r1", 7)),
                albums = listOf(albumWrite("a", "x2", 7)),
                tracks = listOf(trackWrite("a", "t1", 7), trackWrite("a", "t2", 7))
            )
        )

        assertEquals(listOf("x1"), dao.snapshot("a", 10, PLAYLISTS).recent.map { it.id })
        assertEquals(2, dao.snapshot("a", 10, PLAYLISTS).starredTrackCount)
        assertEquals(listOf("p1"), database.playlistDao().getPlaylists("a").map { it.id })
        assertEquals(listOf("x1", "x2"), database.catalogDao().getAlbums("a").map { it.id })
        assertEquals(7L, database.catalogDao().getArtists("a").single().starredAt)
    }

    @Test
    fun `writeHome clears a removed favorite and deletes missing playlists`() = runTest {
        dao.writeHome(
            "a",
            5,
            emptyList(),
            listOf(playlist("a", "p1", 1), playlist("a", "p2", 2)),
            HomeStarredWrite(
                listOf(artist("a", "r1", 7)),
                listOf(albumWrite("a", "x1", 7)),
                listOf(trackWrite("a", "t1", 7), trackWrite("a", "t2", 7))
            )
        )
        dao.writeHome(
            "a",
            6,
            emptyList(),
            listOf(playlist("a", "p2", 2)),
            HomeStarredWrite(emptyList(), emptyList(), listOf(trackWrite("a", "t2", 8)))
        )

        val catalog = database.catalogDao()
        assertNull(catalog.getTracks("a").single { it.id == "t1" }.starredAt)
        assertEquals(8L, catalog.getTracks("a").single { it.id == "t2" }.starredAt)
        assertNull(catalog.getArtists("a").single().starredAt)
        assertNull(catalog.getAlbums("a").single().starredAt)
        assertEquals(listOf("p2"), database.playlistDao().getPlaylists("a").map { it.id })
        assertEquals(1, dao.snapshot("a", 10, PLAYLISTS).starredTrackCount)
    }

    @Test
    fun `writeHome with no playlists removes the playlists of that server only`() = runTest {
        dao.writeHome(
            "a",
            5,
            emptyList(),
            listOf(playlist("a", "p1", 1)),
            HomeStarredWrite(emptyList(), emptyList(), emptyList())
        )
        dao.writeHome(
            "b",
            5,
            emptyList(),
            listOf(playlist("b", "p1", 1)),
            HomeStarredWrite(emptyList(), emptyList(), emptyList())
        )

        dao.writeHome("a", 6, emptyList(), emptyList(), HomeStarredWrite(emptyList(), emptyList(), emptyList()))

        assertTrue(database.playlistDao().getPlaylists("a").isEmpty())
        assertEquals(listOf("p1"), database.playlistDao().getPlaylists("b").map { it.id })
    }

    @Test
    fun `a failing writeHome leaves favorites, playlists and lists unchanged`() = runTest {
        dao.writeHome(
            "a",
            5,
            listOf(
                HomeListWrite(
                    HomeListType.RECENT,
                    listOf(albumWrite("a", "x1")),
                    entries("a", HomeListType.RECENT, "x1")
                )
            ),
            listOf(playlist("a", "p1", 1)),
            HomeStarredWrite(emptyList(), emptyList(), listOf(trackWrite("a", "t1", 7)))
        )

        try {
            dao.writeHome(
                "a",
                6,
                listOf(
                    HomeListWrite(
                        HomeListType.RECENT,
                        listOf(albumWrite("a", "x2")),
                        entries("unknown", HomeListType.RECENT, "x2")
                    )
                ),
                listOf(playlist("a", "p2", 2)),
                HomeStarredWrite(emptyList(), emptyList(), emptyList())
            )
            fail("the foreign key violation must fail the write")
        } catch (_: android.database.sqlite.SQLiteConstraintException) {
            // expected: the whole transaction rolls back
        }

        assertEquals(7L, database.catalogDao().getTracks("a").single().starredAt)
        assertEquals(listOf("p1"), database.playlistDao().getPlaylists("a").map { it.id })
        assertEquals(listOf("x1"), database.catalogDao().getAlbums("a").map { it.id })
        assertEquals(listOf("x1"), dao.snapshot("a", 10, PLAYLISTS).recent.map { it.id })
        dao.observeLists("a").test {
            assertEquals(listOf(HomeListEntity("a", HomeListType.RECENT, 5)), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `clearStarred touches only the given server`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1", 7), track("b", "t1", 7)))
        database.catalogDao().upsertAlbums(listOf(album("a", "x1", 7), album("b", "x1", 7)))
        database.catalogDao().upsertArtists(listOf(artist("a", "r1", 7), artist("b", "r1", 7)))

        dao.clearStarred("a")

        assertNull(database.catalogDao().getTracks("a").single().starredAt)
        assertNotNull(database.catalogDao().getTracks("b").single().starredAt)
        assertNotNull(database.catalogDao().getAlbums("b").single().starredAt)
        assertNotNull(database.catalogDao().getArtists("b").single().starredAt)
        assertNull(database.catalogDao().getAlbums("a").single().starredAt)
    }

    @Test
    fun `a pending favorite survives writeHome`() = runTest {
        val outbox = database.outboxDao()
        database.catalogDao().upsertTracks(listOf(track("a", "t1"), track("a", "t2", starred = 3)))
        database.catalogDao().upsertAlbums(listOf(album("a", "x1", starred = 4)))
        database.catalogDao().upsertArtists(listOf(artist("a", "r1")))
        outbox.starOptimistically("a", StarKind.TRACK, "t1", starred = true, now = 50)
        outbox.starOptimistically("a", StarKind.ALBUM, "x1", starred = false, now = 51)
        outbox.starOptimistically("a", StarKind.ARTIST, "r1", starred = true, now = 52)
        outbox.enqueue("b", StarKind.TRACK, "t2", starred = true, currentStarredAt = null, now = 53)

        // The server does not know the pending actions yet: it still sends the old favorites.
        dao.writeHome(
            serverId = "a",
            fetchedAt = 60,
            lists = listOf(
                HomeListWrite(
                    HomeListType.RECENT,
                    listOf(albumWrite("a", "x1", starred = 4)),
                    entries("a", HomeListType.RECENT, "x1")
                )
            ),
            playlists = emptyList(),
            starred = HomeStarredWrite(
                emptyList(),
                listOf(albumWrite("a", "x1", starred = 4)),
                listOf(trackWrite("a", "t2", starred = 3))
            )
        )

        val tracks = database.catalogDao().getTracks("a").associate { it.id to it.starredAt }
        assertEquals(50L, tracks["t1"])
        assertEquals(3L, tracks["t2"])
        assertNull(database.catalogDao().getAlbums("a").single().starredAt)
        assertEquals(52L, database.catalogDao().getArtists("a").single().starredAt)
    }

    private fun genre(server: String, id: String, albums: Int, songs: Int = albums * 10) =
        GenreEntity(server, id, albums, songs)

    private fun linkedAlbum(server: String, id: String, genre: String) = AlbumWrite(
        album(server, id),
        emptyList(),
        listOf(GenreEntity(server, genre)),
        listOf(AlbumGenreEntity(server, id, genre))
    )

    private val noStars = HomeStarredWrite(emptyList(), emptyList(), emptyList())

    @Test
    fun `an album write from a home list keeps the genre counters`() = runTest {
        dao.writeHome(
            "a",
            5,
            emptyList(),
            emptyList(),
            noStars,
            HomeBrowseWrite(genres = listOf(genre("a", "Jazz", 7)))
        )

        dao.replaceList(
            "a",
            HomeListType.RECENT,
            6,
            listOf(linkedAlbum("a", "x1", "Jazz"), linkedAlbum("a", "x2", "Blues")),
            entries("a", HomeListType.RECENT, "x1", "x2")
        )

        val genres = database.catalogDao().getGenres("a").associate { it.id to (it.albumCount to it.songCount) }
        assertEquals(7 to 70, genres["Jazz"])
        assertEquals(0 to 0, genres["Blues"])
    }

    @Test
    fun `the snapshot reads the random row, the artists, seven main genres and the written genre rows`() = runTest {
        val genres = (1..9).map { genre("a", "G$it", albums = 20 - it) } + genre("a", "Empty", albums = 0)
        dao.writeHome(
            serverId = "a",
            fetchedAt = 5,
            lists = listOf(
                HomeListWrite(
                    HomeListType.RANDOM,
                    listOf(albumWrite("a", "q2"), albumWrite("a", "q1")),
                    entries("a", HomeListType.RANDOM, "q2", "q1")
                ),
                HomeListWrite(
                    HomeListType.genre("G1"),
                    listOf(albumWrite("a", "g1")),
                    entries("a", HomeListType.genre("G1"), "g1")
                ),
                HomeListWrite(
                    HomeListType.genre("G2"),
                    listOf(albumWrite("a", "g2")),
                    entries("a", HomeListType.genre("G2"), "g2")
                )
            ),
            playlists = emptyList(),
            starred = noStars,
            browse = HomeBrowseWrite(listOf(artist("a", "r2"), artist("a", "r1")), genres)
        )

        val snapshot = dao.snapshot("a", 10, PLAYLISTS)

        assertEquals(listOf("q2", "q1"), snapshot.random.map { it.id })
        assertEquals(listOf("r2", "r1"), snapshot.artists.map { it.id })
        assertEquals((1..7).map { "G$it" }, snapshot.genres.map { it.id })
        assertEquals(listOf("G1", "G2"), snapshot.genreAlbums.map { it.name })
        assertEquals(listOf("g1"), snapshot.genreAlbums[0].albums.map { it.id })
        assertEquals(listOf("g2"), snapshot.genreAlbums[1].albums.map { it.id })
    }

    @Test
    fun `the carousels stay the written ones when a counter changes after the refresh`() = runTest {
        val jazz = HomeListType.genre("Jazz")
        val folk = HomeListType.genre("Folk")
        dao.writeHome(
            "a",
            5,
            listOf(
                HomeListWrite(jazz, listOf(albumWrite("a", "j1")), entries("a", jazz, "j1")),
                HomeListWrite(folk, listOf(albumWrite("a", "k1")), entries("a", folk, "k1"))
            ),
            emptyList(),
            noStars,
            HomeBrowseWrite(genres = listOf(genre("a", "Jazz", 9), genre("a", "Folk", 4)))
        )

        database.catalogDao().upsertGenres(listOf(genre("a", "Blues", 20)))

        val snapshot = dao.snapshot("a", 10, PLAYLISTS)
        assertEquals(listOf("Jazz", "Folk"), snapshot.genreAlbums.map { it.name })
        assertEquals(listOf("j1"), snapshot.genreAlbums[0].albums.map { it.id })
        assertEquals(listOf("Blues", "Jazz", "Folk"), snapshot.genres.map { it.id })
    }

    @Test
    fun `a refresh replaces the artists row and the genre lists of the earlier one`() = runTest {
        val genreList = HomeListType.genre("G1")
        dao.writeHome(
            "a",
            5,
            listOf(HomeListWrite(genreList, listOf(albumWrite("a", "g1")), entries("a", genreList, "g1"))),
            emptyList(),
            noStars,
            HomeBrowseWrite(listOf(artist("a", "r1"), artist("a", "r2")), listOf(genre("a", "G1", 3)))
        )
        dao.writeHome(
            "a",
            6,
            emptyList(),
            emptyList(),
            noStars,
            HomeBrowseWrite(listOf(artist("a", "r3")), listOf(genre("a", "G1", 3)))
        )

        val snapshot = dao.snapshot("a", 10, PLAYLISTS)
        assertEquals(listOf("r3"), snapshot.artists.map { it.id })
        assertTrue(snapshot.genreAlbums.isEmpty())
        dao.observeLists("a").test {
            assertTrue(awaitItem().none { it.list == genreList })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the artists row and the genres are read per server`() = runTest {
        dao.writeHome(
            "a",
            5,
            emptyList(),
            emptyList(),
            noStars,
            HomeBrowseWrite(listOf(artist("a", "r1")), listOf(genre("a", "G1", 3)))
        )
        dao.writeHome(
            "b",
            5,
            emptyList(),
            emptyList(),
            noStars,
            HomeBrowseWrite(listOf(artist("b", "r9")), listOf(genre("b", "G9", 3)))
        )

        assertEquals(listOf("r1"), dao.snapshot("a", 10, PLAYLISTS).artists.map { it.id })
        assertEquals(listOf("G9"), dao.snapshot("b", 10, PLAYLISTS).genres.map { it.id })
    }

    @Test
    fun `a write that is not fresh stamps the lists at 0`() = runTest {
        dao.writeHome(
            "a",
            50,
            listOf(
                HomeListWrite(
                    HomeListType.RECENT,
                    listOf(albumWrite("a", "x1")),
                    entries("a", HomeListType.RECENT, "x1")
                )
            ),
            emptyList(),
            noStars,
            fresh = false
        )

        assertEquals(listOf("x1"), dao.snapshot("a", 10, PLAYLISTS).recent.map { it.id })
        dao.observeLists("a").test {
            assertEquals(listOf(HomeListEntity("a", HomeListType.RECENT, 0)), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a pending favorite survives on the home artists and the genre lists`() = runTest {
        val outbox = database.outboxDao()
        database.catalogDao().upsertArtists(listOf(artist("a", "r1")))
        outbox.starOptimistically("a", StarKind.ARTIST, "r1", starred = true, now = 50)
        outbox.starOptimistically("a", StarKind.ALBUM, "g1", starred = true, now = 51)
        val genreList = HomeListType.genre("G1")

        dao.writeHome(
            "a",
            60,
            listOf(HomeListWrite(genreList, listOf(albumWrite("a", "g1")), entries("a", genreList, "g1"))),
            emptyList(),
            noStars,
            HomeBrowseWrite(listOf(artist("a", "r1")), listOf(genre("a", "G1", 1)))
        )

        assertEquals(50L, database.catalogDao().getArtists("a").single().starredAt)
        assertEquals(51L, database.catalogDao().getAlbums("a").single().starredAt)
    }

    @Test
    fun `a starred track without an album keeps the album it is stored with`() = runTest {
        database.catalogDao().upsertTracks(listOf(track("a", "t1")))

        dao.writeHome(
            "a",
            5,
            emptyList(),
            emptyList(),
            HomeStarredWrite(
                emptyList(),
                emptyList(),
                listOf(TrackWrite(track("a", "t1", 7).copy(albumId = null), emptyList(), emptyList(), emptyList()))
            )
        )

        val stored = database.catalogDao().getTracks("a").single()
        assertEquals("al", stored.albumId)
        assertEquals(7L, stored.starredAt)
    }

    @Test
    fun `the home list types include random and genre rows`() {
        assertEquals("random", HomeListType.RANDOM)
        assertEquals("genre:Jazz", HomeListType.genre("Jazz"))
        assertTrue(HomeListType.genre("Jazz").startsWith(HomeListType.GENRE))
    }

    @Test
    fun `the holder delegate reaches the database and flows follow a rebuild`() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val name = "holder-home-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderHomeDao(holder)
        holderDao.replaceList(
            "a",
            HomeListType.RECENT,
            1,
            listOf(albumWrite("a", "x1")),
            entries("a", HomeListType.RECENT, "x1")
        )
        holderDao.writeHome(
            "a",
            2,
            emptyList(),
            listOf(playlist("a", "p1", 1)),
            HomeStarredWrite(emptyList(), emptyList(), emptyList())
        )

        holderDao.observeLists("a").test {
            assertEquals(listOf(HomeListEntity("a", HomeListType.RECENT, 1)), awaitItem())
            holder.closeAndDeleteFiles()
            assertTrue(awaitItem().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
        holder.close()
    }
}
