package party.maigo.music.core.data.home

import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.catalog.CatalogMapper
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.database.dao.HomeDao
import party.maigo.music.core.database.dao.HomeListWrite
import party.maigo.music.core.database.dao.HomeSnapshot
import party.maigo.music.core.database.dao.HomeStarredWrite
import party.maigo.music.core.database.entity.AlbumEntity
import party.maigo.music.core.database.entity.HomeListEntryEntity
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.database.entity.PlaylistEntity
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.home.AlbumCard
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.home.HomeContent
import party.maigo.music.core.model.home.HomeTile
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.PlaylistDto
import party.maigo.music.core.network.opensubsonic.dto.Starred2Dto

class DefaultHomeRepository
@Suppress("LongParameterList")
@Inject
constructor(
    private val dao: HomeDao,
    private val servers: ServerRepository,
    private val provider: MusicProvider,
    private val connectivity: ConnectivityMonitor,
    private val reachability: ServerReachability,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : HomeRepository {
    private val mapper = CatalogMapper(clock)
    private val lock = Mutex()

    /** Number of refreshes that wrote the cache. Bumped under [lock]; read at entry without it, a stale read only
     * makes a forced call refresh once more. */
    @Volatile
    private var writes = 0

    /** Number of series of calls that reached the server side (answered or not). Bumped under [lock]. */
    @Volatile
    private var runs = 0

    /** The network failure of the last series, null when it answered. Guarded by [lock]. */
    private var lastNetworkFailure: DomainError? = null

    /** The network generation when the series behind [lastNetworkFailure] started. Guarded by [lock]. */
    private var failureGeneration = 0L

    /**
     * One invalidation per committed write on a table the home reads triggers one transactional [HomeDao.snapshot],
     * so a refresh costs one read and an emission never mixes the state before and after it. Triggers arriving while
     * a snapshot is read are conflated.
     */
    override fun observeHome(serverId: String): Flow<HomeContent> = dao.observeHomeInvalidation(serverId)
        .conflate()
        .map { dao.snapshot(serverId, ROW_SIZE, MAX_TILES).toContent(serverId) }
        .distinctUntilChanged()
        .flowOn(dispatchers.io)

    private fun HomeSnapshot.toContent(serverId: String): HomeContent {
        val recentAlbums = recent.distinctBy { it.id }
        return HomeContent(
            tiles = tiles(serverId, starredTrackCount, playlists, recentAlbums),
            recent = recentAlbums.map { it.toCard(serverId) },
            frequent = frequent.distinctBy { it.id }.map { it.toCard(serverId) },
            newest = newest.distinctBy { it.id }.map { it.toCard(serverId) },
            isEmptyCache = lists.isEmpty()
        )
    }

    private fun tiles(
        serverId: String,
        starredCount: Int,
        playlists: List<PlaylistEntity>,
        recent: List<AlbumEntity>
    ): List<HomeTile> = buildList {
        if (starredCount > 0) add(HomeTile.Favorites)
        playlists.forEach { add(HomeTile.PlaylistTile(it.id, it.name, cover(serverId, it.coverArtId))) }
        recent.distinctBy { it.id }.forEach { add(HomeTile.AlbumTile(it.id, it.name, cover(serverId, it.coverArtId))) }
    }.take(MAX_TILES)

    private fun AlbumEntity.toCard(serverId: String) = AlbumCard(id, name, displayArtist, cover(serverId, coverArtId))

    private fun cover(serverId: String, coverArtId: String?) = coverArtId?.let { CoverArt(serverId, it) }

    /** True when one of the three album lists is missing or was fetched more than 15 minutes ago. */
    internal suspend fun isStale(serverId: String): Boolean = withContext(dispatchers.io) {
        val fetched = dao.observeLists(serverId).first().associate { it.list to it.fetchedAt }
        val now = clock.nowEpochMillis()
        LISTS.any { list -> fetched[list]?.let { now - it > MAX_AGE_MILLIS } ?: true }
    }

    /**
     * One refresh at a time. A call that waited for the lock re-checks freshness instead of calling the server
     * again: without [force] it returns when the cache is fresh, and a forced call returns when a refresh wrote the
     * cache while it waited. A failed first refresh is retried by the waiting call.
     */
    override suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit> {
        val writesAtEntry = writes
        val runsAtEntry = runs
        val generationAtEntry = connectivity.generation()
        return lock.withLock {
            val networkFailure = lastNetworkFailure
            val alreadyRefreshed = if (force) {
                writes != writesAtEntry
            } else {
                // An unreachable server is asked again even with a fresh cache: only a call can clear the banner.
                !isStale(serverId) && !reachability.unreachable.value
            }
            // A series that failed to reach the server while this call waited: asking again would only wait for
            // another timeout, so the waiter shares its failure, unless the network went away and came back since
            // the series started: that failure is out of date.
            val sharedFailure = networkFailure?.takeIf { runs != runsAtEntry && failureGeneration == generationAtEntry }
            when {
                sharedFailure != null -> AppResult.Failure(sharedFailure)
                alreadyRefreshed -> AppResult.Success(Unit)
                !connectivity.isOnline() -> AppResult.Failure(DomainError.NetworkUnavailable)
                else -> fetchAndWrite(serverId).also {
                    runs++
                    if (it is AppResult.Success) writes++
                }
            }
        }
    }

    private suspend fun fetchAndWrite(serverId: String): AppResult<Unit> = withContext(dispatchers.io) {
        lastNetworkFailure = null
        failureGeneration = connectivity.generation()
        when (val credentials = servers.credentials(serverId)) {
            is AppResult.Failure -> credentials
            is AppResult.Success -> fetchAll(credentials.value).let { fetched ->
                when (fetched) {
                    is AppResult.Failure -> fetched
                    is AppResult.Success -> {
                        reachability.reportSuccess()
                        write(serverId, fetched.value)
                    }
                }
            }
        }
    }

    private class Fetched(
        val lists: Map<String, List<AlbumDto>>,
        val starred: Starred2Dto,
        val playlists: List<PlaylistDto>
    )

    private suspend fun fetchAll(credentials: ServerCredentials): AppResult<Fetched> = coroutineScope {
        val lists = LIST_TYPES.map { (list, type) ->
            list to async { provider.albumList(credentials, type, ROW_SIZE, 0) }
        }
        val starred = async { provider.starred(credentials) }
        val playlists = async { provider.playlists(credentials) }
        val listResults = lists.map { (list, call) -> list to call.await() }
        val starredResult = starred.await()
        val playlistsResult = playlists.await()
        // A refresh cancelled by a sign-out or a server switch must not mark the next server.
        ensureActive()
        val failures = (listResults.map { it.second } + starredResult + playlistsResult)
            .filterIsInstance<AppResult.Failure>()
        // Any network failure tells the server does not answer, whatever the other calls said.
        val networkFailure = failures.firstOrNull { ServerReachability.isNetworkFailure(it.error) }
        lastNetworkFailure = networkFailure?.error
        if (networkFailure != null) reachability.reportFailure(networkFailure.error)
        if (failures.isNotEmpty()) return@coroutineScope failures.first()
        AppResult.Success(
            Fetched(
                lists = listResults.associate { (list, result) -> list to (result as AppResult.Success).value },
                starred = (starredResult as AppResult.Success).value,
                playlists = (playlistsResult as AppResult.Success).value
            )
        )
    }

    private suspend fun write(serverId: String, fetched: Fetched): AppResult<Unit> {
        val now = clock.nowEpochMillis()
        return try {
            dao.writeHome(
                serverId = serverId,
                fetchedAt = now,
                lists = fetched.lists.map { (list, dtos) ->
                    val albums = dtos.map { mapper.album(serverId, it, now).album }
                    val entries = albums.mapIndexed { i, a -> HomeListEntryEntity(serverId, list, i, a.id) }
                    HomeListWrite(list, albums, entries)
                },
                playlists = fetched.playlists.map { mapper.playlist(serverId, it, now) },
                starred = HomeStarredWrite(
                    artists = fetched.starred.artist.map { mapper.artist(serverId, it, now) },
                    albums = fetched.starred.album.map { mapper.album(serverId, it, now).album },
                    tracks = fetched.starred.song.map { mapper.song(serverId, it, now).track }
                )
            )
            AppResult.Success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            AppResult.Failure(e.toStorageError())
        }
    }

    private companion object {
        const val ROW_SIZE = 20
        const val MAX_TILES = 8
        const val MAX_AGE_MILLIS = 15 * 60_000L
        val LIST_TYPES = listOf(
            HomeListType.RECENT to AlbumListQuery.Recent,
            HomeListType.FREQUENT to AlbumListQuery.Frequent,
            HomeListType.NEWEST to AlbumListQuery.Newest
        )
        val LISTS = LIST_TYPES.map { it.first }
    }
}
