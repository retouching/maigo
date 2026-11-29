package party.maigo.music.core.data.library

import androidx.paging.ExperimentalPagingApi
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.PagingSource
import androidx.paging.map
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ConnectivityStatus
import party.maigo.music.core.data.favorites.OutboxFlusher
import party.maigo.music.core.data.refresh.Fetched
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.database.dao.LibraryDao
import party.maigo.music.core.database.dao.PageDao
import party.maigo.music.core.database.entity.GenreEntity
import party.maigo.music.core.database.entity.PageKey
import party.maigo.music.core.database.library.LibraryQueryBuilder
import party.maigo.music.core.database.library.LibrarySource
import party.maigo.music.core.model.library.Genre
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibraryItem
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab
import party.maigo.music.core.network.MusicProvider

/**
 * Builds one pager per list and shape. The mode is « remote » (the rows of the list's server keys, with
 * [LibraryRemoteMediator]) while there is a network ([ConnectivityState.NoConnection] excepted: an unreachable server
 * is still asked, so a pull can clear the banner) or once any part of the list was fetched; else « cache » (every
 * cached row of the server, no mediator, no call). A source the server does not sort reads in arrival order and
 * loads to its end in the background while it is incomplete, then reads in the local sort. A change of mode or of
 * completeness, or a database rebuild ([LibraryDao.observeGeneration]), builds a new pager, so a paging source never
 * outlives its database.
 */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalPagingApi::class)
class DefaultLibraryRepository
@Suppress("LongParameterList")
@Inject
constructor(
    private val dao: LibraryDao,
    private val pages: PageDao,
    private val provider: MusicProvider,
    private val refresher: PageRefresher,
    flusher: OutboxFlusher,
    private val status: ConnectivityStatus,
    private val connectivity: ConnectivityMonitor,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : LibraryRepository {
    private val loader = LibraryPageLoader(dao, provider, refresher, flusher, clock)

    private val background = BackgroundLoads(status, connectivity, pages, clock)

    override fun pages(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Flow<PagingData<LibraryItem>> {
        val plan = LibrarySources.plan(tab, sort, filters, clock.currentYear())
        return dao.observeGeneration().flatMapLatest {
            dao.observeShape(status, serverId, plan).flatMapLatest { shape -> list(serverId, plan, shape) }
        }
    }

    override fun observeListState(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Flow<LibraryListState> {
        val plan = LibrarySources.plan(tab, sort, filters, clock.currentYear())
        return dao.observeGeneration().flatMapLatest {
            dao.observeShape(status, serverId, plan).flatMapLatest { shape ->
                val source = plan.sourceFor(shape.complete).takeIf { shape.remote }
                val key = listKey(serverId, plan)
                combine(
                    dao.observeCount(LibraryQueryBuilder.count(serverId, plan.tab, plan.filters, source)),
                    background.failure(key)
                ) { count, failure ->
                    val complete = !shape.remote || shape.complete
                    LibraryListState(
                        mode = if (shape.remote) LibraryMode.Remote else LibraryMode.Cache,
                        complete = complete,
                        sortApplied = complete || plan.serverSorted,
                        count = count,
                        failure = failure.takeIf { shape.remote && !complete }
                    )
                }
            }
        }.distinctUntilChanged().flowOn(dispatchers.io)
    }

    override suspend fun isStale(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Boolean {
        val plan = LibrarySources.plan(tab, sort, filters, clock.currentYear())
        return withContext(dispatchers.io) {
            firstPartNeedsLoad(pages, serverId, plan.parts.first(), connectivity, clock)
        }
    }

    override fun resume(serverId: String, tab: LibraryTab, sort: LibrarySort, filters: LibraryFilters) {
        background.resume(listKey(serverId, LibrarySources.plan(tab, sort, filters, clock.currentYear())))
    }

    private fun list(serverId: String, plan: LibraryPlan, shape: Shape): Flow<PagingData<LibraryItem>> {
        if (!shape.remote) return pager(serverId, plan, source = null, list = null)
        val key = listKey(serverId, plan)
        val list = background.listLoader(serverId, key, plan.parts, loader)
        val paged = pager(serverId, plan, plan.sourceFor(shape.complete), list)
        return if (plan.serverSorted || shape.complete) {
            paged
        } else {
            flow {
                coroutineScope {
                    launch { background.loadToTheEnd(list, key, PAGE_SIZE) }
                    paged.collect { emit(it) }
                }
            }
        }
    }

    private fun pager(
        serverId: String,
        plan: LibraryPlan,
        source: LibrarySource?,
        list: LibraryListLoader?
    ): Flow<PagingData<LibraryItem>> {
        val query = LibraryQueryBuilder.rows(serverId, plan.tab, plan.sort, plan.filters, source)
        return when (plan.tab) {
            LibraryTab.Albums -> flowOf(list, { dao.albums(query) }) { it.toItem(serverId) }
            LibraryTab.Artists -> flowOf(list, { dao.artists(query) }) { it.toItem(serverId) }
            LibraryTab.Playlists -> flowOf(list, { dao.playlists(query) }) { it.toItem(serverId) }
            LibraryTab.Tracks -> flowOf(list, { dao.tracks(query) }) { it.toItem(serverId) }
        }
    }

    private fun <R : Any> flowOf(
        list: LibraryListLoader?,
        source: () -> PagingSource<Int, R>,
        toItem: (R) -> LibraryItem
    ): Flow<PagingData<LibraryItem>> = Pager(
        config = PagingConfig(pageSize = PAGE_SIZE, prefetchDistance = PREFETCH_DISTANCE, enablePlaceholders = false),
        remoteMediator = list?.let { LibraryRemoteMediator<R>(it) },
        pagingSourceFactory = source
    ).flow.map { data -> data.map { toItem(it) } }

    override fun observeGenres(serverId: String): Flow<List<Genre>> = dao.observeGenres(serverId)
        .map { rows -> rows.map { Genre(it.id, it.albumCount) } }
        .distinctUntilChanged()
        .flowOn(dispatchers.io)

    override suspend fun refreshGenres(serverId: String, force: Boolean): AppResult<Unit> = refresher.refresh(
        serverId = serverId,
        key = PageKey.GENRES,
        force = force,
        fetch = { credentials -> Fetched.of(provider.genres(credentials)) },
        write = { genres, now ->
            dao.writeGenres(
                serverId = serverId,
                genres = genres.filter { it.value.isNotBlank() }.distinctBy { it.value }
                    .map { GenreEntity(serverId, it.value, it.albumCount, it.songCount) },
                fetchedAt = now
            )
        }
    )

    override fun observeIsEmptyLibrary(serverId: String): Flow<Boolean> =
        dao.observeIsEmpty(serverId, LibrarySources.unfilteredAlbumKeys).flowOn(dispatchers.io)

    private companion object {
        const val PAGE_SIZE = 50
        const val PREFETCH_DISTANCE = 20
    }
}

/** Where a list reads from and whether its source is complete. */
private data class Shape(val remote: Boolean, val complete: Boolean)

/** The shape of a list: remote with a network (an unreachable server included) or once loaded, and complete. */
private fun LibraryDao.observeShape(status: ConnectivityStatus, serverId: String, plan: LibraryPlan): Flow<Shape> =
    combine(
        status.state,
        observeAnyFetched(serverId, plan.keys),
        observeComplete(serverId, plan.keys)
    ) { state, loaded, complete -> Shape(remote = state != ConnectivityState.NoConnection || loaded, complete) }
        .distinctUntilChanged()

/** One list of one server: its server keys, which hold ids or a genre name (never log it). */
internal fun listKey(serverId: String, plan: LibraryPlan): String =
    serverId + "\u001f" + plan.keys.joinToString("\u001f")

private fun Clock.currentYear(): Int = Instant.ofEpochMilli(nowEpochMillis()).atZone(zone()).year
