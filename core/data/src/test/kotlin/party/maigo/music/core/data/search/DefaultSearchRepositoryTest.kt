package party.maigo.music.core.data.search

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.data.fakes.FakeSearchDao
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.dao.AlbumWrite
import party.maigo.music.core.database.dao.SearchHit
import party.maigo.music.core.database.dao.SearchKind
import party.maigo.music.core.database.dao.TrackWrite
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.database.search.SearchLimits
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.search.RecentSearch
import party.maigo.music.core.model.search.SearchArtistRef
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchResults
import party.maigo.music.core.model.search.SearchSort
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistRefDto
import party.maigo.music.core.network.opensubsonic.dto.SearchResult3Dto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Suppress("LargeClass") // one repository, one test class sharing its Room and fake server setup
class DefaultSearchRepositoryTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val dispatchers = TestDispatcherProvider(dispatcher)
    private val provider = FakeMusicProvider()
    private val connectivity = FakeConnectivityMonitor()
    private val reachability = ServerReachability()
    private val servers = FakeSessionServerRepository()
    private val logger = RecordingLogger()
    private val session = SessionEvents(servers, logger)
    private val clock = FakeClock(NOW)
    private val searchDao = FakeSearchDao()
    private val mapper = CatalogMapper(clock)
    private lateinit var database: MaigoDatabase
    private lateinit var flusher: OutboxFlusher

    @Before
    fun setUp() = runTest(dispatcher) {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .setQueryCoroutineContext(dispatcher)
            .build()
        database.serverDao().insert(server("s"))
    }

    @After
    fun tearDown() = database.close()

    private fun server(id: String) = ServerEntity(id, "OPEN_SUBSONIC", id, "navidrome", "0.58.0", "1.16.1", true, 1L)

    private fun TestScope.repository(): DefaultSearchRepository {
        flusher = OutboxFlusher(
            backgroundScope,
            database.outboxDao(),
            database.serverDao(),
            servers,
            provider,
            connectivity,
            reachability,
            session,
            clock,
            dispatchers,
            logger
        )
        return DefaultSearchRepository(
            searchDao,
            database.searchRowsDao(),
            database.recentSearchDao(),
            provider,
            servers,
            connectivity,
            reachability,
            session,
            flusher,
            clock,
            dispatchers,
            logger
        )
    }

    private fun song(id: String, title: String = "Song $id", year: Int? = null, artist: String = "Zinc Owls") =
        SongDto(id = id, title = title, albumId = "al-$id", displayArtist = artist, duration = 100, year = year)

    private fun albumDto(id: String, name: String = "Album $id", year: Int? = null) =
        AlbumDto(id = id, name = name, displayArtist = "Zinc Owls", year = year, coverArt = "c-$id")

    private fun artistDto(id: String, name: String = "Artist $id") = ArtistDto(id = id, name = name, albumCount = 2)

    private fun answer(
        songs: List<SongDto> = emptyList(),
        albums: List<AlbumDto> = emptyList(),
        artists: List<ArtistDto> = emptyList()
    ) = provider.searchResult.succeed(SearchResult3Dto(artist = artists, album = albums, song = songs))

    private suspend fun seed(
        songs: List<SongDto> = emptyList(),
        albums: List<AlbumDto> = emptyList(),
        artists: List<ArtistDto> = emptyList(),
        serverId: String = "s"
    ) {
        database.searchRowsDao().write(
            serverId,
            artists = artists.map { mapper.artist(serverId, it, NOW) },
            albums = albums.map {
                mapper.album(serverId, it, NOW).let { m -> AlbumWrite(m.album, m.artists, m.genres, m.albumGenres) }
            },
            tracks = songs.map {
                mapper.song(serverId, it, NOW).let { m -> TrackWrite(m.track, m.artists, m.genres, m.trackGenres) }
            }
        )
    }

    /** Lets work that Room runs on its own threads finish and resume on the test scheduler. */
    private suspend fun TestScope.settle() {
        repeat(3) {
            withContext(Dispatchers.Default) { delay(50) }
            advanceUntilIdle()
        }
    }

    private fun hit(kind: SearchKind, id: String, rank: Double = 0.0) = SearchHit(kind, id, rank)

    private fun searches() = provider.callLog.filter { it.first() == "search" }

    private fun SearchResults.ids() = Triple(tracks.map { it.id }, artists.map { it.id }, albums.map { it.id })

    @Test
    fun `offline the cache answers with no call and no mention`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1")))
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
        connectivity.setOnline(false)
        val repository = repository()

        val results = repository.results("s", "zinc")
            .also { it.launchIn(backgroundScope) }
            .first()
        advanceTimeBy(5_000)

        assertEquals(listOf("t1"), results.tracks.map { it.id })
        assertFalse(results.isServerPending)
        assertTrue(searches().isEmpty())
        assertEquals(0, servers.credentialReads)
    }

    @Test
    fun `the cache arrives at once, then the server results are merged without a duplicate`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1", "Blue")))
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
        answer(songs = listOf(song("t2", "Amber"), song("t1", "Blue")), artists = listOf(artistDto("ar1")))
        val repository = repository()

        repository.results("s", "bl").test {
            val cached = awaitItem()
            assertEquals(Triple(listOf("t1"), emptyList<String>(), emptyList<String>()), cached.ids())
            // Pending from the start of the debounce, so the screen never shows « No results » meanwhile.
            assertTrue(cached.isServerPending)
            advanceTimeBy(DEBOUNCE)
            runCurrent()
            val merged = awaitItem()
            assertFalse(merged.isServerPending)
            assertEquals(Triple(listOf("t1", "t2"), listOf("ar1"), emptyList<String>()), merged.ids())
            cancelAndIgnoreRemainingEvents()
        }
        assertEquals(listOf(listOf("search", "bl", 20, 20, 20)), searches())
    }

    @Test
    fun `the results are pending from the start of the debounce when the server will be asked`() = runTest(dispatcher) {
        answer(songs = listOf(song("t1")))
        val repository = repository()
        val latest = MutableStateFlow(SearchResults.Empty)
        repository.results("s", "zinc").onEach { latest.value = it }.launchIn(backgroundScope)

        runCurrent()
        assertTrue(latest.value.isServerPending)
        advanceTimeBy(DEBOUNCE - 1)
        runCurrent()
        assertTrue(latest.value.isServerPending)
        assertTrue(searches().isEmpty())
        advanceTimeBy(1)
        settle()
        assertFalse(latest.value.isServerPending)
        assertEquals(listOf("t1"), latest.value.tracks.map { it.id })
    }

    @Test
    fun `results are never pending when the server will not be asked`() = runTest(dispatcher) {
        val repository = repository()
        val offline = MutableStateFlow(true)
        connectivity.setOnline(false)
        repository.results("s", "zinc").onEach { offline.value = it.isServerPending }.launchIn(backgroundScope)
        runCurrent()
        assertFalse(offline.value)

        connectivity.setOnline(true)
        val short = MutableStateFlow(true)
        repository.results("s", " é ").onEach { short.value = it.isServerPending }.launchIn(backgroundScope)
        runCurrent()
        assertFalse(short.value)
    }

    @Test
    fun `an item carries its artist links with the cached names`() = runTest(dispatcher) {
        seed(
            songs = listOf(
                SongDto(
                    id = "t1",
                    title = "Blue",
                    albumId = "al1",
                    displayArtist = "Zinc Owls, Pale Fox",
                    duration = 100,
                    artists = listOf(ArtistRefDto("ar1", "Zinc Owls"), ArtistRefDto("ar2", "Pale Fox"))
                )
            ),
            albums = listOf(
                AlbumDto(id = "al1", name = "Quiet", artists = listOf(ArtistRefDto("ar1", "Zinc Owls")))
            ),
            artists = listOf(artistDto("ar1", "Zinc Owls"))
        )
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"), hit(SearchKind.ALBUM, "al1"))
        connectivity.setOnline(false)

        val results = repository().results("s", "x").first()

        // ar2 has no artist row: its name is empty.
        assertEquals(
            listOf(SearchArtistRef("ar1", "Zinc Owls"), SearchArtistRef("ar2", "")),
            results.tracks.single().artists
        )
        assertEquals("ar1", results.albums.single().artistId)
    }

    @Test
    fun `a track without artist link takes the artists of its album`() = runTest(dispatcher) {
        seed(
            songs = listOf(SongDto(id = "t1", title = "Blue", albumId = "al1", displayArtist = "Zinc Owls")),
            albums = listOf(
                AlbumDto(id = "al1", name = "Quiet", artists = listOf(ArtistRefDto("ar1", "Zinc Owls")))
            ),
            artists = listOf(artistDto("ar1", "Zinc Owls"))
        )
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
        connectivity.setOnline(false)

        val track = repository().results("s", "x").first().tracks.single()

        assertEquals(listOf(SearchArtistRef("ar1", "Zinc Owls")), track.artists)
    }

    @Test
    fun `the server is asked only after 300 ms without a new query`() = runTest(dispatcher) {
        answer(songs = listOf(song("t1")))
        val repository = repository()
        val job = repository.results("s", "zinc").launchIn(backgroundScope)

        advanceTimeBy(DEBOUNCE - 1)
        runCurrent()
        assertTrue(searches().isEmpty())
        advanceTimeBy(1)
        runCurrent()

        assertEquals(1, searches().size)
        job.cancel()
    }

    @Test
    fun `a query replaced before the delay never reaches the server`() = runTest(dispatcher) {
        answer(songs = listOf(song("t1")))
        val repository = repository()
        val first = repository.results("s", "zin").launchIn(backgroundScope)
        advanceTimeBy(100)
        first.cancel()
        val second = repository.results("s", "zinc").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        assertEquals(listOf(listOf("search", "zinc", 20, 20, 20)), searches())
        second.cancel()
    }

    @Test
    fun `a query replaced during the call writes nothing`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        answer(songs = listOf(song("t9")))
        provider.searchResult.gate = gate
        provider.searchResult.ignoresCancellation = true
        val repository = repository()
        val job = repository.results("s", "zinc").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()
        assertEquals(1, searches().size)

        job.cancel()
        gate.complete(Unit)
        settle()

        assertEquals(0, database.searchRowsDao().rows("s", listOf("t9"), emptyList(), emptyList()).tracks.size)
    }

    @Test
    fun `a query replaced during a failing call reports nothing`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        provider.searchResult.fail(DomainError.Timeout)
        provider.searchResult.gate = gate
        provider.searchResult.ignoresCancellation = true
        val repository = repository()
        val job = repository.results("s", "zinc").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        job.cancel()
        gate.complete(Unit)
        settle()

        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `a blank query answers empty with no read and no call`() = runTest(dispatcher) {
        val repository = repository()

        val results = repository.results("s", "   ").first()
        advanceTimeBy(5_000)

        assertEquals(SearchResults.Empty, results)
        assertTrue(searches().isEmpty())
        assertTrue(searchDao.queries.isEmpty())
    }

    @Test
    fun `the cache ranks come first and the server-only items follow in the server order`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1"), song("t2")))
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t2", 1.0), hit(SearchKind.TRACK, "t1", 2.0))
        answer(songs = listOf(song("t9"), song("t1"), song("t8")))
        val repository = repository()

        repository.results("s", "song").test {
            awaitItem()
            advanceTimeBy(DEBOUNCE + 1)
            runCurrent()
            var last = awaitItem()
            while (last.isServerPending) last = awaitItem()
            assertEquals(listOf("t2", "t1", "t9", "t8"), last.tracks.map { it.id })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a filter keeps one kind`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1")), albums = listOf(albumDto("al1")), artists = listOf(artistDto("ar1")))
        searchDao.hits = listOf(
            hit(SearchKind.TRACK, "t1"),
            hit(SearchKind.ALBUM, "al1"),
            hit(SearchKind.ARTIST, "ar1")
        )
        connectivity.setOnline(false)
        val repository = repository()

        val all = repository.results("s", "x").first()

        fun ids(filter: SearchFilter) = all.arranged(filter, SearchSort.Relevance).ids()

        assertEquals(Triple(listOf("t1"), listOf("ar1"), listOf("al1")), ids(SearchFilter.All))
        assertEquals(Triple(listOf("t1"), emptyList<String>(), emptyList<String>()), ids(SearchFilter.Tracks))
        assertEquals(Triple(emptyList<String>(), listOf("ar1"), emptyList<String>()), ids(SearchFilter.Artists))
        assertEquals(Triple(emptyList<String>(), emptyList<String>(), listOf("al1")), ids(SearchFilter.Albums))
    }

    @Test
    fun `A to Z sorts by normalized name and Year by year, newest first`() = runTest(dispatcher) {
        seed(
            songs = listOf(
                song("t1", "Charlie", 2001),
                song("t2", "Echo", 2020),
                song("t3", "bravo"),
                song("t4", "Alpha", 2020)
            ),
            albums = listOf(albumDto("a1", "Zed", 2001), albumDto("a2", "Éclair", 2022), albumDto("a3", "Mono", null)),
            artists = listOf(artistDto("r1", "Wren"), artistDto("r2", "Ábel"))
        )
        searchDao.hits = listOf(
            hit(SearchKind.TRACK, "t1", 1.0), hit(SearchKind.TRACK, "t2", 2.0), hit(SearchKind.TRACK, "t3", 3.0),
            hit(SearchKind.TRACK, "t4", 4.0), hit(SearchKind.ALBUM, "a1", 1.0), hit(SearchKind.ALBUM, "a2", 2.0),
            hit(SearchKind.ALBUM, "a3", 3.0), hit(SearchKind.ARTIST, "r1", 1.0), hit(SearchKind.ARTIST, "r2", 2.0)
        )
        connectivity.setOnline(false)
        val repository = repository()

        val all = repository.results("s", "x").first()
        val relevance = all.arranged(SearchFilter.All, SearchSort.Relevance)
        val alphabetical = all.arranged(SearchFilter.All, SearchSort.AToZ)
        val byYear = all.arranged(SearchFilter.All, SearchSort.Year)

        assertEquals(listOf("t1", "t2", "t3", "t4"), relevance.tracks.map { it.id })
        assertEquals(listOf("t4", "t3", "t1", "t2"), alphabetical.tracks.map { it.id })
        assertEquals(listOf("a2", "a3", "a1"), alphabetical.albums.map { it.id })
        assertEquals(listOf("r2", "r1"), alphabetical.artists.map { it.id })
        assertEquals(listOf("t4", "t2", "t1", "t3"), byYear.tracks.map { it.id })
        assertEquals(listOf("a2", "a1", "a3"), byYear.albums.map { it.id })
        assertEquals(listOf("r2", "r1"), byYear.artists.map { it.id })
    }

    @Test
    fun `an item carries its cover and the fields the screen shows`() = runTest(dispatcher) {
        seed(
            songs = listOf(
                SongDto(
                    id = "t1",
                    title = "Blue",
                    albumId = "al1",
                    displayArtist = "Zinc Owls",
                    duration = 100,
                    coverArt = "c-t1"
                )
            ),
            albums = listOf(albumDto("al1", "Quiet Harbour", 2021)),
            artists = listOf(ArtistDto(id = "ar1", name = "Zinc Owls", albumCount = 3, coverArt = "c-ar1"))
        )
        searchDao.hits =
            listOf(hit(SearchKind.TRACK, "t1"), hit(SearchKind.ALBUM, "al1"), hit(SearchKind.ARTIST, "ar1"))
        connectivity.setOnline(false)
        val repository = repository()

        val results = repository.results("s", "x").first()

        val track = results.tracks.single()
        assertEquals("Blue", track.title)
        assertEquals("Zinc Owls", track.artist)
        assertEquals("al1", track.albumId)
        assertEquals(100_000L, track.durationMs)
        assertEquals(CoverArt("s", "c-t1"), track.cover)
        val album = results.albums.single()
        assertEquals("Quiet Harbour", album.name)
        assertEquals(2021, album.year)
        assertEquals(CoverArt("s", "c-al1"), album.cover)
        val artist = results.artists.single()
        assertEquals("Zinc Owls", artist.name)
        assertEquals(3, artist.albumCount)
        assertEquals(CoverArt("s", "c-ar1"), artist.cover)
    }

    @Test
    fun `a server that cannot be reached keeps the cache, is reported and shows nothing`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1")))
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
        provider.searchResult.fail(DomainError.Timeout)
        val repository = repository()

        repository.results("s", "song").test {
            val cached = awaitItem()
            assertEquals(listOf("t1"), cached.tracks.map { it.id })
            assertTrue(cached.isServerPending)
            advanceTimeBy(DEBOUNCE + 1)
            runCurrent()
            // The call failed: the cache stays and the bar stops.
            val settled = awaitItem()
            assertEquals(listOf("t1"), settled.tracks.map { it.id })
            assertFalse(settled.isServerPending)
            expectNoEvents()
            cancelAndIgnoreRemainingEvents()
        }
        assertTrue(reachability.unreachable.value)
        assertTrue(servers.signOutCalls.isEmpty())
    }

    @Test
    fun `an answer clears the unreachable state`() = runTest(dispatcher) {
        answer(songs = listOf(song("t1")))
        val repository = repository()
        repository.results("s", "song").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `an unreachable server is not called`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1")))
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
        reachability.reportFailure(DomainError.Unreachable)
        val repository = repository()

        val results = repository.results("s", "song").first()
        advanceTimeBy(5_000)

        assertEquals(listOf("t1"), results.tracks.map { it.id })
        assertTrue(searches().isEmpty())
    }

    @Test
    fun `rejected credentials sign the server out and keep the cache`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1")))
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
        provider.searchResult.fail(DomainError.Unauthorized)
        val repository = repository()

        repository.results("s", "song").test {
            awaitItem()
            advanceTimeBy(DEBOUNCE + 1)
            runCurrent()
            cancelAndIgnoreRemainingEvents()
        }

        assertEquals(listOf("s"), servers.signOutCalls)
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `a server that answered with another error is not marked unreachable`() = runTest(dispatcher) {
        provider.searchResult.fail(DomainError.ServerError(500))
        val repository = repository()
        repository.results("s", "song").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        assertFalse(reachability.unreachable.value)
        assertTrue(servers.signOutCalls.isEmpty())
    }

    @Test
    fun `a pending favorite survives the server rows`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1")))
        database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = NOW)
        answer(songs = listOf(song("t1")))
        val repository = repository()
        repository.results("s", "song").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        assertEquals(
            NOW,
            database.searchRowsDao().rows("s", listOf("t1"), emptyList(), emptyList()).tracks.single().starredAt
        )
    }

    @Test
    fun `the search text is never logged, even when the write fails`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        answer(songs = listOf(song("t1")))
        provider.searchResult.gate = gate
        val repository = repository()
        repository.results("s", "very secret words").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()
        // The server row disappears during the call: the write breaks its foreign key.
        database.serverDao().delete("s")
        gate.complete(Unit)
        settle()
        repository.record("s", "very secret words")

        assertTrue(logger.entries.any { it.message.startsWith("Search rows not written") })
        assertTrue(logger.entries.none { "secret" in it.message || "secret" in (it.throwable?.message ?: "") })
    }

    @Test
    fun `changing the filter or the sort after the answer makes no new call and keeps the server items`() =
        runTest(dispatcher) {
            seed(songs = listOf(song("t1")))
            searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
            answer(songs = listOf(song("t1"), song("t9")), artists = listOf(artistDto("ar1")))
            val repository = repository()
            val latest = MutableStateFlow(SearchResults.Empty)
            repository.results("s", "song").onEach { latest.value = it }.launchIn(backgroundScope)
            advanceTimeBy(DEBOUNCE + 1)
            runCurrent()

            val tracks = latest.value.arranged(SearchFilter.Tracks, SearchSort.AToZ)
            val artists = latest.value.arranged(SearchFilter.Artists, SearchSort.Year)
            val all = latest.value.arranged(SearchFilter.All, SearchSort.Relevance)

            assertEquals(1, searches().size)
            assertEquals(listOf("t1", "t9"), tracks.tracks.map { it.id })
            assertTrue(tracks.artists.isEmpty())
            assertEquals(listOf("ar1"), artists.artists.map { it.id })
            assertTrue(artists.tracks.isEmpty())
            assertEquals(latest.value, all)
        }

    @Test
    fun `the cache is read with the limits of each kind`() = runTest(dispatcher) {
        connectivity.setOnline(false)
        val repository = repository()

        repository.results("s", "song").first()

        assertEquals(listOf(SearchLimits(tracks = 100, albums = 50, artists = 50)), searchDao.limits.toList())
    }

    @Test
    fun `a one character query is answered by the cache and never sent to the server`() = runTest(dispatcher) {
        seed(songs = listOf(song("t1")))
        searchDao.hits = listOf(hit(SearchKind.TRACK, "t1"))
        answer(songs = listOf(song("t9")))
        val repository = repository()

        val latest = MutableStateFlow(SearchResults.Empty)
        repository.results("s", " é ").onEach { latest.value = it }.launchIn(backgroundScope)
        advanceTimeBy(5_000)

        assertEquals(listOf("t1"), latest.value.tracks.map { it.id })
        assertTrue(searches().isEmpty())
    }

    @Test
    fun `two characters are sent to the server`() = runTest(dispatcher) {
        answer(songs = listOf(song("t9")))
        val repository = repository()
        repository.results("s", "ab").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()

        assertEquals(1, searches().size)
    }

    @Test
    fun `an answer that overlapped a send is asked again once and the second answer is written`() =
        runTest(dispatcher) {
            seed(songs = listOf(song("t1")))
            val gate = CompletableDeferred<Unit>()
            answer(songs = listOf(song("t1"), song("t9")))
            provider.searchResult.gate = gate
            val repository = repository()
            repository.results("s", "song").launchIn(backgroundScope)
            advanceTimeBy(DEBOUNCE + 1)
            runCurrent()
            database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = NOW)
            flusher.flush()
            val second = CompletableDeferred<Unit>()
            provider.searchResult.gate = second
            gate.complete(Unit)
            runCurrent()
            assertEquals(2, searches().size)

            second.complete(Unit)
            settle()

            assertEquals(2, searches().size)
            assertEquals(1, database.searchRowsDao().rows("s", listOf("t9"), emptyList(), emptyList()).tracks.size)
        }

    @Test
    fun `an answer that overlapped a send twice is given up`() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        answer(songs = listOf(song("t9")))
        provider.searchResult.gate = gate
        val repository = repository()
        repository.results("s", "song").launchIn(backgroundScope)
        advanceTimeBy(DEBOUNCE + 1)
        runCurrent()
        database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = NOW)
        flusher.flush()
        val second = CompletableDeferred<Unit>()
        provider.searchResult.gate = second
        gate.complete(Unit)
        runCurrent()
        database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = NOW)
        flusher.flush()
        second.complete(Unit)
        settle()

        assertEquals(2, searches().size)
        assertEquals(0, database.searchRowsDao().rows("s", listOf("t9"), emptyList(), emptyList()).tracks.size)
    }

    @Test
    fun `the recent searches go with the server row`() = runTest(dispatcher) {
        val repository = repository()
        repository.record("s", "zinc")
        assertEquals(1, repository.observeRecent("s").first().size)

        database.serverDao().delete("s")

        assertTrue(repository.observeRecent("s").first().isEmpty())
    }

    @Test
    fun `a recent search is recorded, trimmed, and the latest comes first`() = runTest(dispatcher) {
        val repository = repository()

        assertEquals(AppResult.Success(Unit), repository.record("s", "  Zinc Owls "))
        clock.advanceBy(10)
        repository.record("s", "amber")
        clock.advanceBy(10)
        repository.record("s", "zinc owls")

        assertEquals(
            listOf(RecentSearch("zinc owls"), RecentSearch("amber")),
            repository.observeRecent("s").first()
        )
    }

    @Test
    fun `a blank query is not recorded`() = runTest(dispatcher) {
        val repository = repository()

        assertEquals(AppResult.Success(Unit), repository.record("s", "   "))

        assertTrue(repository.observeRecent("s").first().isEmpty())
    }

    @Test
    fun `only the ten latest recent searches are kept, per server`() = runTest(dispatcher) {
        database.serverDao().insert(server("other"))
        val repository = repository()
        for (i in 1..12) {
            clock.advanceBy(1)
            repository.record("s", "query $i")
        }
        repository.record("other", "elsewhere")

        val recent = repository.observeRecent("s").first()
        assertEquals((12 downTo 3).map { RecentSearch("query $it") }, recent)
        assertEquals(listOf(RecentSearch("elsewhere")), repository.observeRecent("other").first())
    }

    @Test
    fun `one recent search is deleted by any spelling and all can be cleared`() = runTest(dispatcher) {
        val repository = repository()
        repository.record("s", "Zinc")
        clock.advanceBy(1)
        repository.record("s", "amber")

        repository.deleteRecent("s", "ZINC ")
        assertEquals(listOf(RecentSearch("amber")), repository.observeRecent("s").first())
        repository.clearRecent("s")
        assertTrue(repository.observeRecent("s").first().isEmpty())
    }

    @Test
    fun `the recent searches follow each change`() = runTest(dispatcher) {
        val repository = repository()

        repository.observeRecent("s").test {
            assertTrue(awaitItem().isEmpty())
            repository.record("s", "zinc")
            assertEquals(listOf(RecentSearch("zinc")), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
        const val DEBOUNCE = 300L
    }
}
