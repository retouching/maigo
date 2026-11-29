package party.maigo.music.core.data.actions

import androidx.room.Room
import app.cash.turbine.test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.favorites.FavoritesRepository
import party.maigo.music.core.data.pins.DefaultPinsRepository
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.favorites.FavoritesSort
import party.maigo.music.core.model.favorites.FavoritesSummary
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.core.testing.FakeClock
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ItemActionsTest {
    private val scheduler = TestCoroutineScheduler()
    private val dispatcher = StandardTestDispatcher(scheduler)
    private val favorites = RecordingFavorites()
    private val clock = FakeClock(1_000L)
    private lateinit var database: MaigoDatabase
    private lateinit var pins: DefaultPinsRepository
    private lateinit var actions: DefaultItemActions

    @Before
    fun setUp() = runTest(dispatcher) {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), MaigoDatabase::class.java)
            .setQueryCoroutineContext(dispatcher)
            .build()
        database.serverDao().insert(ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L))
        pins = DefaultPinsRepository(database.pinDao(), clock, TestDispatcherProvider(dispatcher))
        actions = DefaultItemActions(favorites, pins)
    }

    @After
    fun tearDown() = database.close()

    private val track = MenuTarget.Track(
        id = "t1",
        title = "Slow Lanterns",
        artists = listOf(ArtistLink("ar1", ArtistRole.ARTIST)),
        albumId = "al1",
        cover = CoverArt("s", "c1"),
        favorite = false
    )
    private val album = MenuTarget.Album(
        "al1",
        "Paper Lanterns",
        "Zinc Owls",
        "ar1",
        CoverArt("s", "c-al1"),
        false,
        false
    )
    private val artist = MenuTarget.Artist("ar1", "Zinc Owls", 2, CoverArt("s", "c-ar1"), false, false)
    private val playlist = MenuTarget.Playlist("pl1", "Night Drive", "Mika", 12, null, false)

    @Test
    fun `toggleFavorite stars the matching kind`() = runTest(dispatcher) {
        actions.toggleFavorite("s", track)
        actions.toggleFavorite("s", album)
        actions.toggleFavorite("s", artist)

        assertEquals(
            listOf(
                Triple("s", FavoriteKind.Track, "t1"),
                Triple("s", FavoriteKind.Album, "al1"),
                Triple("s", FavoriteKind.Artist, "ar1")
            ),
            favorites.toggles
        )
    }

    @Test
    fun `a playlist has no favorite`() = runTest(dispatcher) {
        assertEquals(AppResult.Success(Unit), actions.toggleFavorite("s", playlist))
        assertEquals(emptyList<Triple<String, FavoriteKind, String>>(), favorites.toggles)
    }

    @Test
    fun `toggleFavorite passes the failure on`() = runTest(dispatcher) {
        favorites.result = AppResult.Failure(party.maigo.music.core.model.DomainError.StorageError)
        assertEquals(favorites.result, actions.toggleFavorite("s", album))
    }

    @Test
    fun `togglePin pins with the copy of the target and a second call unpins`() = runTest(dispatcher) {
        actions.togglePin("s", album)
        clock.advanceBy(10)
        actions.togglePin("s", artist)
        clock.advanceBy(10)
        actions.togglePin("s", playlist)

        val pinned = pins.observePins("s").let { flow -> flow.map { list -> list.map { it.kind to it.subtitle } } }
        pinned.test {
            assertEquals(
                listOf(
                    PinKind.Playlist to "Mika",
                    PinKind.Artist to null,
                    PinKind.Album to "Zinc Owls"
                ),
                awaitItem()
            )
            actions.togglePin("s", album)
            assertEquals(listOf(PinKind.Playlist to "Mika", PinKind.Artist to null), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `a track cannot be pinned`() = runTest(dispatcher) {
        assertEquals(AppResult.Success(Unit), actions.togglePin("s", track))
        pins.observePins("s").test {
            assertEquals(emptyList<Any>(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the menu state follows the star, its pending flag and the pin while open`() = runTest(dispatcher) {
        actions.observeMenuState("s", album).test {
            assertEquals(album, awaitItem())

            favorites.states.value = mapOf(FavoriteKind.Album to FavoriteState(starred = true, pending = true))
            assertEquals(album.copy(favorite = true, favoritePending = true), awaitItem())

            actions.togglePin("s", album)
            assertEquals(album.copy(favorite = true, favoritePending = true, pinned = true), awaitItem())

            favorites.states.value = mapOf(FavoriteKind.Album to FavoriteState(starred = true, pending = false))
            assertEquals(album.copy(favorite = true, pinned = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `the menu state of a track and a playlist`() = runTest(dispatcher) {
        actions.observeMenuState("s", track).test {
            assertEquals(track, awaitItem())
            favorites.states.value = mapOf(FavoriteKind.Track to FavoriteState(starred = true, pending = false))
            assertEquals(track.copy(favorite = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        actions.observeMenuState("s", playlist).test {
            assertEquals(playlist, awaitItem())
            actions.togglePin("s", playlist)
            assertEquals(playlist.copy(pinned = true), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private class RecordingFavorites : FavoritesRepository {
        override fun observeFetched(serverId: String): Flow<Boolean> = flowOf(true)

        val toggles = mutableListOf<Triple<String, FavoriteKind, String>>()
        val states = MutableStateFlow<Map<FavoriteKind, FavoriteState>>(emptyMap())
        var result: AppResult<Unit> = AppResult.Success(Unit)

        override fun observeState(serverId: String, kind: FavoriteKind, id: String): Flow<FavoriteState> =
            states.map { it[kind] ?: FavoriteState.NotStarred }

        override suspend fun toggle(serverId: String, kind: FavoriteKind, id: String): AppResult<Unit> {
            toggles += Triple(serverId, kind, id)
            return result
        }

        override fun observeTracks(serverId: String, sort: FavoritesSort): Flow<List<FavoriteTrack>> = emptyFlow()

        override fun observeAlbums(serverId: String, sort: FavoritesSort): Flow<List<FavoriteAlbum>> = emptyFlow()

        override fun observeArtists(serverId: String, sort: FavoritesSort): Flow<List<FavoriteArtist>> = emptyFlow()

        override fun observeSummary(serverId: String, kind: FavoriteKind): Flow<FavoritesSummary> = emptyFlow()

        override suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit> = AppResult.Success(Unit)
    }
}
