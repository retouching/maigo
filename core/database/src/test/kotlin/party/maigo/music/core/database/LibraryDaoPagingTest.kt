package party.maigo.music.core.database

import android.content.Context
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingSource
import androidx.paging.testing.asSnapshot
import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import party.maigo.music.core.database.dao.HolderLibraryDao
import party.maigo.music.core.database.dao.LibraryDao
import party.maigo.music.core.database.dao.LibraryRows
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.AlbumArtistEntity
import party.maigo.music.core.database.entity.AlbumGenreEntity
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.entity.TrackArtistEntity
import party.maigo.music.core.database.entity.TrackGenreEntity
import party.maigo.music.core.database.library.LibraryQuery
import party.maigo.music.core.database.library.LibraryQueryBuilder
import party.maigo.music.core.database.library.LibrarySource
import party.maigo.music.core.model.library.Decade
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab

@RunWith(RobolectricTestRunner::class)
class LibraryDaoPagingTest {
    private lateinit var database: MaigoDatabase
    private lateinit var dao: LibraryDao

    private val key = PageKey.library("albums", "newest")

    @Before
    fun setUp() = runTest {
        database = TestRows.inMemoryDatabase()
        dao = database.libraryDao()
        database.serverDao().insert(server("a"))
        database.serverDao().insert(server("b"))
    }

    @After
    fun tearDown() = database.close()

    @Suppress("LongParameterList") // a fixture with a default for each column the tests vary
    private fun albumWrite(
        id: String,
        server: String = "a",
        starred: Long? = null,
        year: Int? = 2020,
        created: Long? = 1,
        nameNorm: String = "album $id",
        artists: List<String> = emptyList(),
        genres: List<String> = emptyList()
    ) = AlbumWrite(
        album = album(server, id, starred).copy(year = year, createdAt = created, nameNorm = nameNorm),
        artists = artists.mapIndexed { i, a -> AlbumArtistEntity(server, id, a, "ALBUM_ARTIST", i) },
        genres = genres.map { GenreEntity(server, it) },
        albumGenres = genres.map { AlbumGenreEntity(server, id, it) }
    )

    @Suppress("LongParameterList") // a fixture with a default for each column the tests vary
    private fun trackWrite(
        id: String,
        albumId: String? = "al1",
        starred: Long? = null,
        year: Int? = 2020,
        artists: List<String> = emptyList(),
        genres: List<String> = emptyList()
    ) = TrackWrite(
        track = track("a", id, starred).copy(albumId = albumId, year = year),
        artists = artists.mapIndexed { i, a -> TrackArtistEntity("a", id, a, "ARTIST", i) },
        genres = genres.map { GenreEntity("a", it) },
        trackGenres = genres.map { TrackGenreEntity("a", id, it) }
    )

    private fun playlist(id: String, name: String = "Playlist $id") =
        PlaylistEntity("a", id, name, "owner", false, 3, 1000, 1, null, 1)

    private suspend fun albums(ids: List<String>, position: Int = 0, end: Boolean = false, k: String = key) =
        dao.writePage(
            serverId = "a",
            key = k,
            rows = LibraryRows.Albums(ids.map { albumWrite(it) }),
            position = position,
            nextOffset = position + ids.size,
            endReached = end,
            fetchedAt = 100
        )

    private fun query(
        tab: LibraryTab = LibraryTab.Albums,
        sort: LibrarySort = LibrarySort.AToZ,
        filters: LibraryFilters = LibraryFilters.None,
        source: LibrarySource? = null,
        serverId: String = "a"
    ) = LibraryQueryBuilder.rows(serverId, tab, sort, filters, source)

    private suspend fun <T : Any> snapshot(source: () -> PagingSource<Int, T>): List<T> =
        Pager(PagingConfig(pageSize = 50, enablePlaceholders = false), pagingSourceFactory = source).flow.asSnapshot()

    private suspend fun albumIds(query: LibraryQuery) = snapshot { dao.albums(query) }.map { it.id }

    @Test
    fun `a first part is read in server order, then a second part follows it`() = runTest {
        assertTrue(albums(listOf("c", "a", "b")))
        assertTrue(albums(listOf("e", "d"), position = 3, end = true))

        val source = LibrarySource(listOf(key), inSourceOrder = true)
        assertEquals(
            listOf("c", "a", "b", "e", "d"),
            albumIds(query(sort = LibrarySort.RecentlyAdded, source = source))
        )
        assertEquals(listOf("c", "a", "b", "e", "d"), dao.entryIds("a", key))
        val fetch = database.pageDao().fetch("a", key)
        assertEquals(100L, fetch?.fetchedAt)
        assertEquals(5, fetch?.nextOffset)
        assertEquals(true, fetch?.endReached)
        assertEquals(5, dao.entryCount("a", key))
    }

    @Test
    fun `an item the server repeats where two parts meet is kept once`() = runTest {
        albums(listOf("a1", "a2", "a3"))

        // The server's list shifted by one between the calls: a3 comes again at the head of the next part.
        dao.writePage("a", key, LibraryRows.Albums(listOf(albumWrite("a3"), albumWrite("a4"))), 3, 5, false, 200)

        assertEquals(listOf("a1", "a2", "a3", "a4"), dao.entryIds("a", key))
        val source = LibrarySource(listOf(key), inSourceOrder = true)
        assertEquals(listOf("a1", "a2", "a3", "a4"), albumIds(query(source = source)))
        assertEquals(5, database.pageDao().fetch("a", key)?.nextOffset)
    }

    @Test
    fun `a refresh replaces the entries of the key and keeps the rows for the cache`() = runTest {
        albums(listOf("a1", "a2", "a3"))

        albums(listOf("a9"), end = true)

        assertEquals(listOf("a9"), dao.entryIds("a", key))
        assertEquals(listOf("a1", "a2", "a3", "a9"), albumIds(query()))
    }

    @Test
    fun `a next part without a first part writes nothing`() = runTest {
        assertFalse(albums(listOf("a4"), position = 3))

        assertEquals(emptyList<String>(), dao.entryIds("a", key))
        assertNull(database.pageDao().fetch("a", key))
        assertEquals(emptyList<String>(), albumIds(query()))
    }

    @Test
    fun `a part that is not fresh leaves the page stale`() = runTest {
        dao.writePage("a", key, LibraryRows.Albums(listOf(albumWrite("a1"))), 0, 1, false, 100, fresh = false)
        assertEquals(0L, database.pageDao().fetch("a", key)?.fetchedAt)

        albums(listOf("a1"))
        dao.writePage("a", key, LibraryRows.Albums(listOf(albumWrite("a2"))), 1, 2, false, 300, fresh = false)
        assertEquals(0L, database.pageDao().fetch("a", key)?.fetchedAt)
    }

    @Test
    fun `a pending star wins over every kind the library writes`() = runTest {
        val outbox = database.outboxDao()
        outbox.enqueue("a", StarKind.ALBUM, "al1", starred = false, currentStarredAt = 5, now = 20)
        outbox.enqueue("a", StarKind.ARTIST, "ar1", starred = true, currentStarredAt = null, now = 21)
        outbox.enqueue("a", StarKind.TRACK, "t1", starred = true, currentStarredAt = null, now = 22)

        dao.writePage("a", key, LibraryRows.Albums(listOf(albumWrite("al1", starred = 5))), 0, 1, true, 100)
        dao.writePage("a", PageKey.LIBRARY_ARTISTS, LibraryRows.Artists(listOf(artist("a", "ar1"))), 0, 1, true, 100)
        dao.writePage(
            "a",
            PageKey.library("tracks", "all"),
            LibraryRows.Tracks(listOf(trackWrite("t1"))),
            0,
            1,
            true,
            100
        )

        assertNull(database.catalogDao().getAlbums("a").single().starredAt)
        assertEquals(21L, database.catalogDao().getArtists("a").single().starredAt)
        assertEquals(22L, database.catalogDao().getTracks("a").single().starredAt)
    }

    @Test
    fun `the cache is filtered by favorites, decades and genres, ties broken by id`() = runTest {
        dao.writePage(
            "a",
            key,
            LibraryRows.Albums(
                listOf(
                    albumWrite("b", starred = 1, year = 2015, nameNorm = "same", genres = listOf("Rock")),
                    albumWrite("a", starred = 1, year = 2012, nameNorm = "same", genres = listOf("Rock", "Jazz")),
                    albumWrite("c", starred = null, year = 2015, nameNorm = "same", genres = listOf("Rock")),
                    albumWrite("d", starred = 1, year = 1995, nameNorm = "first", genres = listOf("Jazz")),
                    albumWrite("e", starred = 1, year = null, nameNorm = "none", genres = listOf("Pop"))
                )
            ),
            0,
            5,
            true,
            100
        )

        assertEquals(listOf("d", "e", "a", "b", "c"), albumIds(query()))
        assertEquals(listOf("d", "e", "a", "b"), albumIds(query(filters = LibraryFilters(favoritesOnly = true))))
        assertEquals(
            listOf("a", "b", "c"),
            albumIds(query(filters = LibraryFilters(decades = setOf(Decade.Y2010s))))
        )
        assertEquals(
            listOf("d", "a", "b"),
            albumIds(
                query(filters = LibraryFilters(decades = setOf(Decade.Y2010s, Decade.Before2000), favoritesOnly = true))
            )
        )
        assertEquals(listOf("d", "a"), albumIds(query(filters = LibraryFilters(genres = setOf("Jazz")))))
        assertEquals(
            listOf("b", "c", "a", "d", "e"),
            albumIds(query(sort = LibrarySort.Year))
        )
        assertEquals(emptyList<String>(), albumIds(query(serverId = "b")))
    }

    @Test
    fun `albums sort by date added, unknown dates last`() = runTest {
        dao.writePage(
            "a",
            key,
            LibraryRows.Albums(
                listOf(albumWrite("a", created = 5), albumWrite("b", created = null), albumWrite("c", created = 9))
            ),
            0,
            3,
            true,
            100
        )

        assertEquals(listOf("c", "a", "b"), albumIds(query(sort = LibrarySort.RecentlyAdded)))
    }

    @Test
    fun `an album row carries its first album artist`() = runTest {
        dao.writePage(
            "a",
            key,
            LibraryRows.Albums(listOf(albumWrite("al1", artists = listOf("ar2", "ar1")))),
            0,
            1,
            true,
            1
        )

        val row = snapshot { dao.albums(query()) }.single()

        assertEquals("ar2", row.artistId)
        assertEquals("Artist", row.displayArtist)
        assertEquals(2020, row.year)
    }

    @Test
    fun `a source read through several keys shows an item listed twice once`() = runTest {
        albums(listOf("a1", "a2"), k = "k1", end = true)
        albums(listOf("a2", "a3"), k = "k2", end = true)
        albums(listOf("x"), k = "other", end = true)

        val ids = albumIds(query(source = LibrarySource(listOf("k1", "k2"), coversGenres = true)))

        assertEquals(listOf("a1", "a2", "a3"), ids)
    }

    @Test
    fun `several keys in arrival order show the first key, then the second, an item once at its first place`() =
        runTest {
            albums(listOf("b", "x"), k = "k1", end = true)
            albums(listOf("x", "a", "c"), k = "k2")

            val ids = albumIds(query(source = LibrarySource(listOf("k1", "k2"), inSourceOrder = true)))

            assertEquals(listOf("b", "x", "a", "c"), ids)
        }

    @Test
    fun `favorites from the cache show a star the list does not hold yet`() = runTest {
        val starred = PageKey.library("albums", "starred")
        dao.writePage(
            "a",
            starred,
            LibraryRows.Albums(listOf(albumWrite("z", starred = 1), albumWrite("m", starred = 1))),
            0,
            2,
            false,
            100
        )
        // Starred on its page after the list was fetched.
        database.catalogDao().upsertAlbums(listOf(album("a", "b", starred = 5), album("a", "n")))
        val favorites = LibraryFilters(favoritesOnly = true)

        val loading =
            query(
                filters = favorites,
                source = LibrarySource(listOf(starred), inSourceOrder = true, starsFromCache = true)
            )
        val complete = query(filters = favorites, source = LibrarySource(listOf(starred), starsFromCache = true))

        assertEquals(listOf("z", "m", "b"), albumIds(loading))
        assertEquals(listOf("b", "m", "z"), albumIds(complete))
    }

    @Test
    fun `favorites from the cache list only starred rows, even without the favorites filter`() = runTest {
        val starred = PageKey.library("albums", "starred")
        dao.writePage("a", starred, LibraryRows.Albums(listOf(albumWrite("z", starred = 1))), 0, 1, false, 100)
        database.catalogDao().upsertAlbums(listOf(album("a", "b", starred = 5), album("a", "n")))

        val loading = query(source = LibrarySource(listOf(starred), inSourceOrder = true, starsFromCache = true))
        val complete = query(source = LibrarySource(listOf(starred), starsFromCache = true))

        assertEquals(listOf("z", "b"), albumIds(loading))
        assertEquals(listOf("b", "z"), albumIds(complete))
    }

    @Test
    fun `a complete fresh starred list unstars the rows it no longer lists, pending stars kept`() = runTest {
        val starred = PageKey.library("tracks", "starred")
        database.catalogDao().upsertTracks(
            listOf(
                track("a", "old", starred = 3),
                track("a", "pending", starred = null),
                track("a", "other", starred = 4)
            )
        )
        database.catalogDao().upsertAlbums(listOf(album("a", "al", starred = 9)))
        database.outboxDao().enqueue("a", StarKind.TRACK, "pending", starred = true, currentStarredAt = null, now = 20)

        dao.writePage(
            "a",
            starred,
            LibraryRows.Tracks(listOf(trackWrite("kept", starred = 7))),
            position = 0,
            nextOffset = 1,
            endReached = true,
            fetchedAt = 100,
            clearsStars = true
        )

        val stars = database.catalogDao().getTracks("a").associate { it.id to it.starredAt }
        assertEquals(mapOf("kept" to 7L, "old" to null, "other" to null, "pending" to 20L), stars)
        // Another kind keeps its stars.
        assertEquals(9L, database.catalogDao().getAlbums("a").single().starredAt)
    }

    @Test
    fun `a starred list clears no star while incomplete or not fresh`() = runTest {
        val starred = PageKey.library("albums", "starred")
        database.catalogDao().upsertAlbums(listOf(album("a", "old", starred = 3)))

        dao.writePage(
            "a",
            starred,
            LibraryRows.Albums(listOf(albumWrite("a1", starred = 1))),
            0,
            1,
            false,
            100,
            clearsStars = true
        )
        assertEquals(3L, database.catalogDao().getAlbums("a").single { it.id == "old" }.starredAt)
        dao.writePage(
            "a",
            starred,
            LibraryRows.Albums(listOf(albumWrite("a2", starred = 1))),
            1,
            2,
            true,
            100,
            fresh = false,
            clearsStars = true
        )
        assertEquals(3L, database.catalogDao().getAlbums("a").single { it.id == "old" }.starredAt)

        dao.writePage(
            "a",
            starred,
            LibraryRows.Albums(listOf(albumWrite("a2", starred = 1))),
            1,
            2,
            true,
            100,
            clearsStars = true
        )
        assertNull(database.catalogDao().getAlbums("a").single { it.id == "old" }.starredAt)
        assertEquals(1L, database.catalogDao().getAlbums("a").single { it.id == "a1" }.starredAt)
    }

    @Test
    fun `a list is complete once every key was loaded to its end`() = runTest {
        dao.observeComplete("a", listOf("k1", "k2")).test {
            assertFalse(awaitItem())
            albums(listOf("a1"), k = "k1", end = true)
            expectNoEvents()
            albums(listOf("a2"), k = "k2", end = true)
            assertTrue(awaitItem())
            dao.restartParts("a", listOf("k2"))
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `tracks read their artists in order and the album cover when they have none`() = runTest {
        database.catalogDao().upsertAlbums(listOf(album("a", "al1").copy(coverArtId = "c-al1")))
        val withCover = trackWrite("t2", artists = listOf("ar9", "ar1", "ar5"))
        dao.writePage(
            "a",
            PageKey.library("tracks", "all"),
            LibraryRows.Tracks(
                listOf(
                    trackWrite("t1"),
                    TrackWrite(withCover.track.copy(coverArtId = "c-t2"), withCover.artists, emptyList(), emptyList())
                )
            ),
            0,
            2,
            true,
            1
        )

        val rows = snapshot { dao.tracks(query(tab = LibraryTab.Tracks)) }

        assertEquals(listOf("t1", "t2"), rows.map { it.id })
        assertEquals("c-al1", rows[0].coverArtId)
        assertEquals("c-t2", rows[1].coverArtId)
        assertNull(rows[0].artistIds)
        assertEquals(listOf("ar9", "ar1", "ar5"), LibraryDao.artistIdsOf(rows[1].artistIds))
    }

    @Test
    fun `tracks are filtered by favorites, decade and genre`() = runTest {
        dao.writePage(
            "a",
            PageKey.library("tracks", "all"),
            LibraryRows.Tracks(
                listOf(
                    trackWrite("t1", starred = 1, year = 2011, genres = listOf("Pop")),
                    trackWrite("t2", starred = null, year = 2011, genres = listOf("Rock")),
                    trackWrite("t3", starred = 1, year = 2001, genres = listOf("Rock"))
                )
            ),
            0,
            3,
            true,
            1
        )
        fun ids(filters: LibraryFilters) = query(tab = LibraryTab.Tracks, filters = filters)

        assertEquals(
            listOf("t1", "t3"),
            snapshot {
                dao.tracks(ids(LibraryFilters(favoritesOnly = true)))
            }.map { it.id }
        )
        assertEquals(
            listOf("t1", "t2"),
            snapshot {
                dao.tracks(ids(LibraryFilters(decades = setOf(Decade.Y2010s))))
            }.map { it.id }
        )
        assertEquals(
            listOf("t2", "t3"),
            snapshot {
                dao.tracks(ids(LibraryFilters(genres = setOf("Rock"))))
            }.map { it.id }
        )
    }

    @Test
    fun `an artist matches a genre through its cached albums`() = runTest {
        dao.writePage(
            "a",
            PageKey.LIBRARY_ARTISTS,
            LibraryRows.Artists(listOf(artist("a", "ar1"), artist("a", "ar2", starred = 3), artist("a", "ar3"))),
            0,
            3,
            true,
            1
        )
        dao.writePage(
            "a",
            key,
            LibraryRows.Albums(
                listOf(
                    albumWrite("al1", artists = listOf("ar1"), genres = listOf("Jazz")),
                    albumWrite("al2", artists = listOf("ar2"), genres = listOf("Rock"))
                )
            ),
            0,
            2,
            true,
            1
        )
        fun ids(filters: LibraryFilters) = query(tab = LibraryTab.Artists, filters = filters)

        assertEquals(listOf("ar1", "ar2", "ar3"), snapshot { dao.artists(ids(LibraryFilters.None)) }.map { it.id })
        assertEquals(listOf("ar1"), snapshot { dao.artists(ids(LibraryFilters(genres = setOf("Jazz")))) }.map { it.id })
        assertEquals(listOf("ar2"), snapshot { dao.artists(ids(LibraryFilters(favoritesOnly = true))) }.map { it.id })
    }

    @Test
    fun `the full playlist list drops the playlists the server no longer has`() = runTest {
        val playlists = PageKey.LIBRARY_PLAYLISTS
        dao.writePage(
            "a",
            playlists,
            LibraryRows.Playlists(listOf(playlist("p1"), playlist("p2")), complete = true),
            0,
            2,
            true,
            1
        )

        dao.writePage(
            "a",
            playlists,
            LibraryRows.Playlists(listOf(playlist("p2", "alpha"), playlist("p3", "Beta")), complete = true),
            0,
            2,
            true,
            2
        )

        val rows = snapshot { dao.playlists(query(tab = LibraryTab.Playlists)) }
        assertEquals(listOf("p2", "p3"), rows.map { it.id })
        assertEquals("owner", rows.first().ownerName)
        assertEquals(3, rows.first().songCount)
    }

    @Test
    fun `genres are listed by album count then name, and a page write keeps their counters`() = runTest {
        dao.writeGenres(
            "a",
            listOf(GenreEntity("a", "Rock", 3, 30), GenreEntity("a", "Jazz", 9, 10), GenreEntity("a", "Blues", 3, 5)),
            fetchedAt = 100
        )
        assertEquals(100L, database.pageDao().fetch("a", PageKey.GENRES)?.fetchedAt)

        dao.writePage(
            "a",
            key,
            LibraryRows.Albums(listOf(albumWrite("al1", genres = listOf("Rock", "Funk")))),
            0,
            1,
            true,
            1
        )
        dao.writePage(
            "a",
            PageKey.library("tracks", "all"),
            LibraryRows.Tracks(listOf(trackWrite("t1", genres = listOf("Jazz")))),
            0,
            1,
            true,
            1
        )

        assertEquals(
            listOf("Jazz" to 9, "Blues" to 3, "Rock" to 3, "Funk" to 0),
            dao.observeGenres("a").first().map { it.id to it.albumCount }
        )
        assertEquals(30, dao.observeGenres("a").first().single { it.id == "Rock" }.songCount)
        assertEquals(emptyList<GenreEntity>(), dao.observeGenres("b").first())
    }

    @Test
    fun `the count follows the filtered rows`() = runTest {
        val count = LibraryQueryBuilder.count("a", LibraryTab.Albums, LibraryFilters(favoritesOnly = true), null)
        dao.observeCount(count).test {
            assertEquals(0, awaitItem())
            dao.writePage(
                "a",
                key,
                LibraryRows.Albums(listOf(albumWrite("a1", starred = 1), albumWrite("a2"))),
                0,
                2,
                true,
                1
            )
            assertEquals(1, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the library is empty only once the server answered no album at all`() = runTest {
        val keys = listOf(key, "other")
        dao.observeIsEmpty("a", keys).test {
            assertFalse(awaitItem())
            dao.writePage("a", key, LibraryRows.Albums(emptyList()), 0, 0, false, 1)
            expectNoEvents()
            dao.writePage("a", key, LibraryRows.Albums(emptyList()), 0, 0, true, 2)
            assertTrue(awaitItem())
            albums(listOf("a1"), end = true)
            assertFalse(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a key is known as loaded once any of its parts was fetched`() = runTest {
        dao.observeAnyFetched("a", listOf("k1", "k2")).test {
            assertFalse(awaitItem())
            albums(listOf("a1"), k = "k2")
            assertTrue(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertFalse(dao.observeAnyFetched("b", listOf("k1", "k2")).first())
    }

    @Test
    fun `restarting parts loads them again from their start and keeps their entries`() = runTest {
        albums(listOf("a1", "a2"), k = "k1", end = true)
        albums(listOf("a3"), k = "k2", end = true)

        dao.restartParts("a", listOf("k2"))

        val k1 = database.pageDao().fetch("a", "k1")
        val k2 = database.pageDao().fetch("a", "k2")
        assertEquals(true, k1?.endReached)
        assertEquals(false, k2?.endReached)
        assertEquals(0, k2?.nextOffset)
        assertEquals(100L, k2?.fetchedAt)
        assertEquals(listOf("a3"), dao.entryIds("a", "k2"))
    }

    @Test
    fun `a write invalidates the paging source`() = runTest {
        albums(listOf("a1"))
        val source = dao.albums(query())
        val invalidated = CompletableDeferred<Unit>()
        source.registerInvalidatedCallback { invalidated.complete(Unit) }
        Pager(PagingConfig(pageSize = 50), pagingSourceFactory = { source }).flow.asSnapshot()

        albums(listOf("a2"))

        withTimeout(5_000) { invalidated.await() }
        assertTrue(source.invalid)
    }

    @Test
    fun `the holder delegate reaches the database and its generation follows a rebuild`() = runTest {
        val context: Context = RuntimeEnvironment.getApplication()
        val name = "holder-library-test.db"
        context.deleteDatabase(name)
        val holder = MaigoDatabaseHolder(context.getDatabasePath(name)) {
            Room.databaseBuilder(context, MaigoDatabase::class.java, name).allowMainThreadQueries().build()
        }
        holder.database.serverDao().insert(server("a"))
        val holderDao = HolderLibraryDao(holder)
        assertTrue(
            holderDao.writePage("a", key, LibraryRows.Albums(listOf(albumWrite("a1"))), 0, 1, true, 1)
        )
        holderDao.writeGenres("a", listOf(GenreEntity("a", "Rock", 1, 1)), 1)
        holderDao.restartParts("a", listOf(key))
        assertEquals(1, holderDao.entryCount("a", key))
        assertEquals(listOf("a1"), holderDao.entryIds("a", key))
        assertEquals(listOf("a1"), snapshot { holderDao.albums(query()) }.map { it.id })
        assertEquals(
            1,
            holderDao.observeCount(LibraryQueryBuilder.count("a", LibraryTab.Albums, LibraryFilters.None, null)).first()
        )
        assertEquals(listOf("Rock"), holderDao.observeGenres("a").first().map { it.id })
        assertTrue(holderDao.observeAnyFetched("a", listOf(key)).first())
        assertFalse(holderDao.observeComplete("a", listOf(key)).first())
        assertFalse(holderDao.observeIsEmpty("a", listOf(key)).first())
        assertEquals(0, snapshot { holderDao.artists(query(tab = LibraryTab.Artists)) }.size)
        assertEquals(0, snapshot { holderDao.playlists(query(tab = LibraryTab.Playlists)) }.size)
        assertEquals(0, snapshot { holderDao.tracks(query(tab = LibraryTab.Tracks)) }.size)

        holderDao.observeGeneration().test {
            val first = awaitItem()
            holder.closeAndDeleteFiles()
            assertEquals(first + 1, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(emptyList<String>(), snapshot { holderDao.albums(query()) }.map { it.id })
        holder.close()
        context.deleteDatabase(name)
    }
}
