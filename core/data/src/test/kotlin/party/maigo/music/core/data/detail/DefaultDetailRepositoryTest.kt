package party.maigo.music.core.data.detail

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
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
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.fakes.FakeConnectivityMonitor
import party.maigo.music.core.data.fakes.FakeMusicProvider
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.detail.ArtistAlbum
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.AlbumWithSongsDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistRefDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistWithAlbumsDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistWithEntriesDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class DefaultDetailRepositoryTest {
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

    private fun TestScope.repository(): DefaultDetailRepository {
        val refresher = PageRefresher(
            servers,
            database.pageDao(),
            connectivity,
            reachability,
            session,
            clock,
            dispatchers,
            logger
        )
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
        return DefaultDetailRepository(database.detailDao(), provider, refresher, flusher, clock, dispatchers)
    }

    @Suppress("LongParameterList") // a fixture with a default for each field the tests vary
    private fun song(
        id: String,
        number: Int,
        disc: Int? = null,
        artists: List<ArtistRefDto> = listOf(ArtistRefDto("ar1", "Zinc Owls")),
        display: String = "Zinc Owls",
        starred: String? = null,
        albumId: String? = "al1",
        cover: String? = null
    ) = SongDto(
        id = id,
        title = "Song $id",
        albumId = albumId,
        track = number,
        discNumber = disc,
        artists = artists,
        displayArtist = display,
        duration = 100 + number,
        starred = starred,
        coverArt = cover
    )

    private fun albumDto(songs: List<SongDto>, starred: String? = null) = AlbumWithSongsDto(
        id = "al1",
        name = "Quiet Harbour",
        displayArtist = "Zinc Owls",
        artists = listOf(ArtistRefDto("ar1", "Zinc Owls")),
        year = 2021,
        songCount = songs.size,
        duration = 600,
        starred = starred,
        coverArt = "c-al1",
        song = songs
    )

    private fun serve(album: AlbumWithSongsDto) {
        provider.albumResults[album.id] = FakeMusicProvider.Programmed(AppResult.Success(album))
    }

    private fun calls(name: String) = provider.callLog.count { it.first() == name }

    @Test
    fun `an empty cache emits null for each page`() = runTest(dispatcher) {
        val repository = repository()

        assertNull(repository.observeAlbum("s", "al1").first())
        assertNull(repository.observeArtist("s", "ar1").first())
        assertNull(repository.observePlaylist("s", "p1").first())
    }

    @Test
    fun `an album is written then read with its header and one disc`() = runTest(dispatcher) {
        serve(
            albumDto(
                listOf(song("t2", 2, starred = "2025-01-01T00:00:00Z", cover = "c-t2"), song("t1", 1)),
                "2025-01-02T00:00:00Z"
            )
        )
        val repository = repository()

        assertEquals(AppResult.Success(Unit), repository.refreshAlbum("s", "al1", force = false))

        val album = repository.observeAlbum("s", "al1").first()
        assertEquals("Quiet Harbour", album?.name)
        assertEquals(ArtistLink("ar1", ArtistRole.ALBUM_ARTIST), album?.artist)
        assertEquals("Zinc Owls", album?.displayArtist)
        assertEquals(2021, album?.year)
        assertEquals(2, album?.songCount)
        assertEquals(600_000L, album?.durationMs)
        assertEquals(CoverArt("s", "c-al1"), album?.cover)
        assertEquals(true, album?.favorite)
        assertEquals(1, album?.discs?.size)
        val tracks = album?.discs?.single()?.tracks.orEmpty()
        assertEquals(1, album?.discs?.single()?.number)
        assertEquals(listOf("t1", "t2"), tracks.map { it.id })
        assertEquals(listOf(1, 2), tracks.map { it.number })
        assertEquals(listOf(101_000L, 102_000L), tracks.map { it.durationMs })
        assertEquals(listOf(false, true), tracks.map { it.favorite })
        assertEquals(listOf("al1", "al1"), tracks.map { it.albumId })
        assertEquals(listOf(CoverArt("s", "c-al1"), CoverArt("s", "c-t2")), tracks.map { it.cover })
    }

    @Test
    fun `a track without an album id in the answer still belongs to the album`() = runTest(dispatcher) {
        serve(albumDto(listOf(song("t1", 1, albumId = null))))
        val repository = repository()

        repository.refreshAlbum("s", "al1", force = false)

        val track = repository.observeAlbum("s", "al1").first()?.discs?.single()?.tracks?.single()
        assertEquals("al1", track?.albumId)
    }

    @Test
    fun `several discs give one group each in order, a track without a disc number goes on disc 1`() =
        runTest(dispatcher) {
            serve(albumDto(listOf(song("b2", 1, disc = 2), song("a2", 2, disc = 1), song("a1", 1), song("b1", 2, 2))))
            val repository = repository()

            repository.refreshAlbum("s", "al1", force = false)

            val discs = repository.observeAlbum("s", "al1").first()?.discs.orEmpty()
            assertEquals(listOf(1, 2), discs.map { it.number })
            assertEquals(
                listOf(listOf("a1", "a2"), listOf("b2", "b1")),
                discs.map { disc ->
                    disc.tracks.map { it.id }
                }
            )
        }

    @Test
    fun `a track names its artists only when they differ from the album artist`() = runTest(dispatcher) {
        val guests = listOf(ArtistRefDto("ar1", "Zinc Owls"), ArtistRefDto("ar9", "Mint Foxes"))
        serve(
            albumDto(
                listOf(
                    song("same", 1),
                    song("guests", 2, artists = guests, display = "Zinc Owls & Mint Foxes"),
                    song("other", 3, artists = listOf(ArtistRefDto("ar9", "Mint Foxes")), display = "Mint Foxes"),
                    song("nolink", 4, artists = emptyList(), display = "Zinc Owls"),
                    song("nolinkother", 5, artists = emptyList(), display = "Pine Lynx")
                )
            )
        )
        val repository = repository()

        repository.refreshAlbum("s", "al1", force = false)

        val tracks = repository.observeAlbum("s", "al1").first()?.discs?.single()?.tracks.orEmpty()
        assertEquals(
            listOf("same" to false, "guests" to true, "other" to true, "nolink" to false, "nolinkother" to true),
            tracks.map { it.id to it.showArtists }
        )
        val guestsTrack = tracks.single { it.id == "guests" }
        assertEquals(
            listOf(ArtistLink("ar1", ArtistRole.ARTIST), ArtistLink("ar9", ArtistRole.ARTIST)),
            guestsTrack.artists
        )
        assertEquals("Zinc Owls & Mint Foxes", guestsTrack.displayArtist)
    }

    @Test
    fun `an album refresh is fresh for 15 minutes, forced calls go through, an old page is fetched again`() =
        runTest(dispatcher) {
            serve(albumDto(listOf(song("t1", 1))))
            val repository = repository()

            repository.refreshAlbum("s", "al1", force = false)
            repository.refreshAlbum("s", "al1", force = false)
            assertEquals(1, calls("album"))
            assertEquals(NOW, database.pageDao().fetch("s", PageKey.album("al1"))?.fetchedAt)

            repository.refreshAlbum("s", "al1", force = true)
            assertEquals(2, calls("album"))

            clock.advanceBy(PageRefresher.MAX_AGE_MILLIS + 1)
            repository.refreshAlbum("s", "al1", force = false)
            assertEquals(3, calls("album"))
        }

    @Test
    fun `an album the server does not have is NotFound and writes nothing`() = runTest(dispatcher) {
        provider.albumResults["al1"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.NotFound))
        val repository = repository()

        assertEquals(AppResult.Failure(DomainError.NotFound), repository.refreshAlbum("s", "al1", force = false))

        assertNull(repository.observeAlbum("s", "al1").first())
        assertNull(database.pageDao().fetch("s", PageKey.album("al1")))
    }

    @Test
    fun `offline the cache answers and the refresh makes no call`() = runTest(dispatcher) {
        serve(albumDto(listOf(song("t1", 1))))
        val repository = repository()
        repository.refreshAlbum("s", "al1", force = false)
        connectivity.setOnline(false)

        assertEquals(
            AppResult.Failure(DomainError.NetworkUnavailable),
            repository.refreshAlbum("s", "al1", force = true)
        )
        assertEquals(1, calls("album"))
        assertEquals(1, repository.observeAlbum("s", "al1").first()?.discs?.single()?.tracks?.size)
    }

    @Test
    fun `rejected credentials sign the server out`() = runTest(dispatcher) {
        provider.albumResults["al1"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.Unauthorized))
        val repository = repository()

        assertEquals(AppResult.Failure(DomainError.Unauthorized), repository.refreshAlbum("s", "al1", force = false))
        assertEquals(listOf("s"), servers.signOutCalls)
    }

    @Test
    fun `a pending favorite survives the refresh on the album and its tracks`() = runTest(dispatcher) {
        serve(albumDto(listOf(song("t1", 1), song("t2", 2, starred = "2025-01-01T00:00:00Z")), "2025-01-02T00:00:00Z"))
        val repository = repository()
        repository.refreshAlbum("s", "al1", force = false)
        database.outboxDao().toggle("s", StarKind.ALBUM, "al1", now = 5_000L)
        database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = 5_001L)
        database.outboxDao().toggle("s", StarKind.TRACK, "t2", now = 5_002L)

        // The server has not taken the changes yet.
        repository.refreshAlbum("s", "al1", force = true)

        val album = repository.observeAlbum("s", "al1").first()
        assertEquals(false, album?.favorite)
        assertEquals(listOf(true, false), album?.discs?.single()?.tracks?.map { it.favorite })
    }

    @Test
    fun `the star shown follows a toggle while the page is open`() = runTest(dispatcher) {
        serve(albumDto(listOf(song("t1", 1))))
        val repository = repository()
        repository.refreshAlbum("s", "al1", force = false)

        repository.observeAlbum("s", "al1").test {
            assertFalse(awaitItem()?.discs?.single()?.tracks?.single()?.favorite == true)
            database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = 7_000L)
            assertTrue(awaitItem()?.discs?.single()?.tracks?.single()?.favorite == true)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a favorite waiting to be sent is flagged on the album, its track and the artist, then cleared`() =
        runTest(dispatcher) {
            serve(albumDto(listOf(song("t1", 1), song("t2", 2))))
            provider.artistResults["ar1"] =
                FakeMusicProvider.Programmed(AppResult.Success(ArtistWithAlbumsDto(id = "ar1", name = "Zinc Owls")))
            val repository = repository()
            repository.refreshAlbum("s", "al1", force = false)
            repository.refreshArtist("s", "ar1", force = false)

            repository.observeAlbum("s", "al1").test {
                val before = awaitItem()
                assertEquals(false, before?.favoritePending)
                database.outboxDao().toggle("s", StarKind.ALBUM, "al1", now = 5_000L)
                database.outboxDao().toggle("s", StarKind.TRACK, "t2", now = 5_001L)
                database.outboxDao().toggle("s", StarKind.ARTIST, "ar1", now = 5_002L)
                var album = awaitItem()
                while (album?.discs?.single()?.tracks?.last()?.favoritePending != true) album = awaitItem()
                assertEquals(true, album.favoritePending)
                assertEquals(true, album.favorite)
                assertEquals(listOf(false, true), album.discs.single().tracks.map { it.favoritePending })
                assertEquals(true, repository.observeArtist("s", "ar1").first()?.favoritePending)

                database.outboxDao().deleteIfUnchanged("s", StarKind.TRACK, "t2", createdAt = 5_001L)
                assertEquals(listOf(false, false), awaitItem()?.discs?.single()?.tracks?.map { it.favoritePending })
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a track names the artists the cache knows`() = runTest(dispatcher) {
        serve(
            albumDto(
                listOf(
                    song(
                        "t1",
                        1,
                        artists = listOf(ArtistRefDto("ar1", "Zinc Owls"), ArtistRefDto("ar9", "Paper Kites")),
                        display = "Zinc Owls, Paper Kites"
                    )
                )
            )
        )
        provider.artistResults["ar1"] =
            FakeMusicProvider.Programmed(AppResult.Success(ArtistWithAlbumsDto(id = "ar1", name = "Zinc Owls")))
        val repository = repository()
        repository.refreshArtist("s", "ar1", force = false)
        repository.refreshAlbum("s", "al1", force = false)

        val track = repository.observeAlbum("s", "al1").first()?.discs?.single()?.tracks?.single()
        assertEquals(mapOf("ar1" to "Zinc Owls"), track?.artistNames)
    }

    @Test
    fun `a refresh that overlapped a send writes but leaves the page stale`() = runTest(dispatcher) {
        serve(albumDto(listOf(song("t1", 1))))
        val repository = repository()
        repository.refreshAlbum("s", "al1", force = false)
        val gate = CompletableDeferred<Unit>()
        provider.albumResults.getValue("al1").gate = gate
        val refreshing = async { repository.refreshAlbum("s", "al1", force = true) }
        runCurrent()
        assertEquals(2, calls("album"))

        database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = NOW)
        flusher.flush()
        gate.complete(Unit)
        assertEquals(AppResult.Success(Unit), refreshing.await())

        assertEquals(0L, database.pageDao().fetch("s", PageKey.album("al1"))?.fetchedAt)
        provider.albumResults.getValue("al1").gate = null
        repository.refreshAlbum("s", "al1", force = false)
        assertEquals(3, calls("album"))
    }

    @Test
    fun `an artist refresh that overlapped a send writes but leaves the page stale`() = runTest(dispatcher) {
        provider.artistResults["ar1"] =
            FakeMusicProvider.Programmed(AppResult.Success(ArtistWithAlbumsDto(id = "ar1", name = "Zinc Owls")))
        val repository = repository()
        repository.refreshArtist("s", "ar1", force = false)
        val gate = CompletableDeferred<Unit>()
        provider.artistResults.getValue("ar1").gate = gate
        val refreshing = async { repository.refreshArtist("s", "ar1", force = true) }
        runCurrent()
        assertEquals(2, calls("artist"))

        sendStar()
        gate.complete(Unit)
        assertEquals(AppResult.Success(Unit), refreshing.await())

        assertEquals(0L, database.pageDao().fetch("s", PageKey.artist("ar1"))?.fetchedAt)
        provider.artistResults.getValue("ar1").gate = null
        repository.refreshArtist("s", "ar1", force = false)
        assertEquals(3, calls("artist"))
    }

    @Test
    fun `a playlist refresh that overlapped a send writes but leaves the page stale`() = runTest(dispatcher) {
        provider.playlistResults["p1"] = FakeMusicProvider.Programmed(
            AppResult.Success(PlaylistWithEntriesDto(id = "p1", name = "Evening Mix", entry = listOf(song("t1", 1))))
        )
        val repository = repository()
        repository.refreshPlaylist("s", "p1", force = false)
        val gate = CompletableDeferred<Unit>()
        provider.playlistResults.getValue("p1").gate = gate
        val refreshing = async { repository.refreshPlaylist("s", "p1", force = true) }
        runCurrent()
        assertEquals(2, calls("playlist"))

        sendStar()
        gate.complete(Unit)
        assertEquals(AppResult.Success(Unit), refreshing.await())

        assertEquals(0L, database.pageDao().fetch("s", PageKey.playlist("p1"))?.fetchedAt)
        provider.playlistResults.getValue("p1").gate = null
        repository.refreshPlaylist("s", "p1", force = false)
        assertEquals(3, calls("playlist"))
    }

    private suspend fun sendStar() {
        database.outboxDao().toggle("s", StarKind.TRACK, "t1", now = NOW)
        flusher.flush()
    }

    @Test
    fun `an artist is read with its albums, newest first, and its image`() = runTest(dispatcher) {
        provider.artistResults["ar1"] = FakeMusicProvider.Programmed(
            AppResult.Success(
                ArtistWithAlbumsDto(
                    id = "ar1",
                    name = "Zinc Owls",
                    albumCount = 3,
                    starred = "2025-01-01T00:00:00Z",
                    coverArt = "c-ar1",
                    album = listOf(
                        AlbumDto(
                            id = "b",
                            name = "Blue Field",
                            displayArtist = "Zinc Owls",
                            year = 2019,
                            coverArt = "c-b"
                        ),
                        AlbumDto(id = "a", name = "Amber Sky", displayArtist = "Zinc Owls", year = 2023),
                        AlbumDto(id = "c", name = "Cold Pier", displayArtist = "Zinc Owls", year = 2019)
                    )
                )
            )
        )
        val repository = repository()

        assertEquals(AppResult.Success(Unit), repository.refreshArtist("s", "ar1", force = false))

        val artist = repository.observeArtist("s", "ar1").first()
        assertEquals("Zinc Owls", artist?.name)
        assertEquals(3, artist?.albumCount)
        assertEquals(CoverArt("s", "c-ar1"), artist?.cover)
        assertEquals(true, artist?.favorite)
        assertEquals(
            listOf(
                ArtistAlbum(AlbumCard("a", "Amber Sky", "Zinc Owls", null), 2023),
                ArtistAlbum(AlbumCard("b", "Blue Field", "Zinc Owls", CoverArt("s", "c-b")), 2019),
                ArtistAlbum(AlbumCard("c", "Cold Pier", "Zinc Owls", null), 2019)
            ),
            artist?.albums
        )
    }

    @Test
    fun `an artist without an image has no cover, and a page without albums is empty`() = runTest(dispatcher) {
        provider.artistResults["ar1"] =
            FakeMusicProvider.Programmed(AppResult.Success(ArtistWithAlbumsDto(id = "ar1", name = "Zinc Owls")))
        val repository = repository()

        repository.refreshArtist("s", "ar1", force = false)

        val artist = repository.observeArtist("s", "ar1").first()
        assertNull(artist?.cover)
        assertEquals(emptyList<ArtistAlbum>(), artist?.albums)
        assertEquals(false, artist?.favorite)
    }

    @Test
    fun `an artist refresh keeps a pending star, is fresh, and reports NotFound`() = runTest(dispatcher) {
        provider.artistResults["ar1"] =
            FakeMusicProvider.Programmed(AppResult.Success(ArtistWithAlbumsDto(id = "ar1", name = "Zinc Owls")))
        provider.artistResults["gone"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.NotFound))
        val repository = repository()
        repository.refreshArtist("s", "ar1", force = false)
        database.outboxDao().toggle("s", StarKind.ARTIST, "ar1", now = 9_000L)

        repository.refreshArtist("s", "ar1", force = false)
        assertEquals(1, calls("artist"))
        repository.refreshArtist("s", "ar1", force = true)

        assertEquals(true, repository.observeArtist("s", "ar1").first()?.favorite)
        assertEquals(AppResult.Failure(DomainError.NotFound), repository.refreshArtist("s", "gone", force = false))
        assertNull(repository.observeArtist("s", "gone").first())
    }

    @Test
    fun `a playlist is read in order with its owner, tracks naming their artists and a mosaic of four covers`() =
        runTest(dispatcher) {
            provider.playlistResults["p1"] = FakeMusicProvider.Programmed(
                AppResult.Success(
                    PlaylistWithEntriesDto(
                        id = "p1",
                        name = "Evening Mix",
                        owner = "river",
                        songCount = 6,
                        duration = 700,
                        coverArt = "c-p1",
                        entry = listOf(
                            song("t3", 3, albumId = "alC", cover = "c-C"),
                            song("t1", 1, albumId = "alA", cover = "c-A"),
                            song("t3", 3, albumId = "alC", cover = "c-C"),
                            song("t2", 2, albumId = "alB", cover = null),
                            song("t4", 4, albumId = "alD", cover = "c-D", starred = "2025-01-01T00:00:00Z"),
                            song("t5", 5, albumId = "alE", cover = "c-E"),
                            song("t6", 6, albumId = "alF", cover = "c-F")
                        )
                    )
                )
            )
            val repository = repository()

            assertEquals(AppResult.Success(Unit), repository.refreshPlaylist("s", "p1", force = false))

            val playlist = repository.observePlaylist("s", "p1").first()
            assertEquals("Evening Mix", playlist?.name)
            assertEquals("river", playlist?.owner)
            assertEquals(6, playlist?.songCount)
            assertEquals(700_000L, playlist?.durationMs)
            assertEquals(CoverArt("s", "c-p1"), playlist?.cover)
            assertEquals(listOf("t3", "t1", "t3", "t2", "t4", "t5", "t6"), playlist?.tracks?.map { it.id })
            assertEquals(
                listOf(CoverArt("s", "c-C"), CoverArt("s", "c-A"), CoverArt("s", "c-D"), CoverArt("s", "c-E")),
                playlist?.mosaic
            )
            assertEquals(true, playlist?.tracks?.all { it.showArtists })
            assertEquals(listOf(null, null, null, null, null, null, null), playlist?.tracks?.map { it.number })
            assertEquals(true, playlist?.tracks?.single { it.id == "t4" }?.favorite)
        }

    @Test
    fun `a playlist refresh replaces its tracks and reports NotFound`() = runTest(dispatcher) {
        provider.playlistResults["p1"] = FakeMusicProvider.Programmed(
            AppResult.Success(PlaylistWithEntriesDto(id = "p1", name = "Evening Mix", entry = listOf(song("t1", 1))))
        )
        val repository = repository()
        repository.refreshPlaylist("s", "p1", force = false)
        provider.playlistResults.getValue("p1").succeed(
            PlaylistWithEntriesDto(id = "p1", name = "Evening Mix", entry = listOf(song("t2", 2)))
        )
        repository.refreshPlaylist("s", "p1", force = true)

        assertEquals(listOf("t2"), repository.observePlaylist("s", "p1").first()?.tracks?.map { it.id })
        assertEquals(emptyList<CoverArt>(), repository.observePlaylist("s", "p1").first()?.mosaic)
        provider.playlistResults["p2"] = FakeMusicProvider.Programmed(AppResult.Failure(DomainError.NotFound))
        assertEquals(AppResult.Failure(DomainError.NotFound), repository.refreshPlaylist("s", "p2", force = false))
        assertNull(repository.observePlaylist("s", "p2").first())
    }

    @Test
    fun `the pages of another server are not read`() = runTest(dispatcher) {
        serve(albumDto(listOf(song("t1", 1))))
        val repository = repository()
        repository.refreshAlbum("s", "al1", force = false)

        assertNull(repository.observeAlbum("other", "al1").first())
    }

    @Test
    fun `a page that cannot be stored is a storage error`() = runTest(dispatcher) {
        serve(albumDto(listOf(song("t1", 1))))
        val repository = repository()
        database.openHelper.writableDatabase.execSQL("DROP TABLE album_genres")

        assertEquals(AppResult.Failure(DomainError.StorageError), repository.refreshAlbum("s", "al1", force = false))
        assertNull(repository.observeAlbum("s", "al1").first())
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
