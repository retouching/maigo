package party.maigo.music.core.data.search

import android.content.Context
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import java.lang.reflect.Proxy
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.database.MaigoDatabase
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.search.SearchIndexCallback
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchSort
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto

/**
 * Real FTS5 on a SQLCipher database: rows written the way a `search3` answer is written are found again offline.
 * Run on a device or an emulator (no server: any call to it fails the test).
 */
class SearchRepositoryOnDeviceTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "search-repository-test.db"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var database: MaigoDatabase
    private lateinit var repository: DefaultSearchRepository

    private object Offline : ConnectivityMonitor {
        override val online: StateFlow<Boolean> = MutableStateFlow(false)

        override fun isOnline(): Boolean = false
    }

    private object FixedClock : Clock {
        override fun nowEpochMillis(): Long = NOW

        override fun zone(): ZoneId = ZoneOffset.UTC
    }

    private object IoDispatchers : DispatcherProvider {
        override val io: CoroutineDispatcher = Dispatchers.IO
        override val default: CoroutineDispatcher = Dispatchers.Default
        override val main: CoroutineDispatcher = Dispatchers.Default
        override val mainImmediate: CoroutineDispatcher = Dispatchers.Default
    }

    private object NoopLogger : AppLogger {
        override fun debug(tag: String, message: String) = Unit

        override fun info(tag: String, message: String) = Unit

        override fun warn(tag: String, message: String, throwable: Throwable?) = Unit

        override fun error(tag: String, message: String, throwable: Throwable?) = Unit
    }

    /** A stand-in whose every call fails: the repository must not reach the server offline. */
    private inline fun <reified T : Any> unreachable(): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
            error("Unexpected call to ${method.name}")
        } as T

    @Before
    fun setUp() {
        System.loadLibrary("sqlcipher")
        context.deleteDatabase(dbName)
        database = Room.databaseBuilder(context, MaigoDatabase::class.java, dbName)
            .openHelperFactory(SupportOpenHelperFactory(ByteArray(32) { 7 }))
            .addCallback(SearchIndexCallback(NoopLogger))
            .build()
        val clock = FixedClock
        val dispatchers = IoDispatchers
        val servers = unreachable<ServerRepository>()
        val provider = unreachable<MusicProvider>()
        val reachability = ServerReachability()
        val session = SessionEvents(servers, NoopLogger)
        val flusher = OutboxFlusher(
            scope,
            database.outboxDao(),
            database.serverDao(),
            servers,
            provider,
            Offline,
            reachability,
            session,
            clock,
            dispatchers,
            NoopLogger
        )
        repository = DefaultSearchRepository(
            database.searchDao(),
            database.searchRowsDao(),
            database.recentSearchDao(),
            provider,
            servers,
            Offline,
            reachability,
            session,
            flusher,
            clock,
            dispatchers,
            NoopLogger
        )
    }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
        context.deleteDatabase(dbName)
    }

    @Test
    fun rowsWrittenFromASearchAnswerAreFoundOfflineByFts5() = runBlocking {
        database.serverDao().insert(ServerEntity("s", "OPEN_SUBSONIC", "s", "navidrome", "0.58.0", "1.16.1", true, 1L))
        val mapper = CatalogMapper(FixedClock)
        database.searchRowsDao().write(
            "s",
            artists = listOf(mapper.artist("s", ArtistDto(id = "ar1", name = "Zinc Owls", albumCount = 2), NOW)),
            albums = listOf(
                mapper.album(
                    "s",
                    AlbumDto(id = "al1", name = "Quiet Harbour", displayArtist = "Zinc Owls"),
                    NOW
                ).toWrite()
            ),
            tracks = listOf(
                mapper.song(
                    "s",
                    SongDto(id = "t1", title = "Harbour Lights", displayArtist = "Zinc Owls", duration = 90),
                    NOW
                ).toWrite()
            )
        )

        val results = repository.results("s", "harbour").first()

        assertEquals(listOf("t1"), results.tracks.map { it.id })
        assertEquals(listOf("al1"), results.albums.map { it.id })
        assertEquals(emptyList<String>(), results.artists.map { it.id })
        assertEquals(false, results.isServerPending)
        val artists = repository.results("s", "zinc").first().arranged(SearchFilter.Artists, SearchSort.Relevance)
        assertEquals(listOf("ar1"), artists.artists.map { it.id })
        assertEquals(emptyList<String>(), artists.tracks.map { it.id })
    }

    private companion object {
        const val NOW = 1_700_000_000_000L
    }
}
