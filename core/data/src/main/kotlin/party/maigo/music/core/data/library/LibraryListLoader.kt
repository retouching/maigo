package party.maigo.music.core.data.library

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.refresh.PageRefresher
import party.maigo.music.core.database.dao.PageDao
import party.maigo.music.core.model.DomainError

/**
 * Loads the [parts] of one library list, for its pager's [LibraryRemoteMediator] and for the background loading of a
 * source that is not sorted by the server. One load at a time ([Mutex]), so the two never fetch the same part twice.
 *
 * - [firstLoad] runs once: nothing while the first part was fetched less than 15 minutes ago or offline, else a
 *   refresh.
 * - [refresh] loads the first part from offset 0 and replaces its entries, then makes the other parts load again from
 *   their start (their rows stay until then, so the list does not shrink). A successful one calls [onRefreshed] (the
 *   background loading starts again: a pull that worked clears its failure).
 * - [loadNext] loads the first part that is not complete from its `next_offset`; a part ends when the server gives
 *   fewer items than asked (or answers whole). It succeeds with true once the last part is complete.
 * - Offline (no usable network), while something is left to load: [DomainError.NetworkUnavailable] without a call
 *   (the [PageRefresher] answers it), so a retry goes on from where the list stopped. A complete list ends, online or
 *   not.
 */
internal class LibraryListLoader
@Suppress("LongParameterList")
constructor(
    private val serverId: String,
    private val parts: List<SourcePart>,
    private val loader: LibraryPageLoader,
    private val pages: PageDao,
    private val connectivity: ConnectivityMonitor,
    private val clock: Clock,
    private val onRefreshed: () -> Unit = {}
) {
    init {
        require(parts.isNotEmpty()) { "A list has at least one part" }
    }

    private val lock = Mutex()

    /** True once the first load ran or was skipped. Guarded by [lock]. */
    private var firstDone = false

    /** What the last first load or refresh gave, for a [firstLoad] that comes after. Guarded by [lock]. */
    private var firstResult: AppResult<Boolean>? = null

    /** True when the first load must call the server: the first part is missing or stale, and the network is there. */
    suspend fun needsFirstLoad(): Boolean = firstPartNeedsLoad(pages, serverId, parts.first(), connectivity, clock)

    /**
     * Runs the first load once, for whoever comes first (the pager's initial refresh or the background loading):
     * a refresh when [needsFirstLoad], else nothing. A later caller gets the same result, so a failure the background
     * loading met also fails the pager's refresh. Null when there was nothing to do.
     */
    suspend fun firstLoad(size: Int): AppResult<Boolean>? = lock.withLock {
        if (!firstDone) {
            firstDone = true
            firstResult = if (needsFirstLoad()) refreshLocked(size) else null
        }
        firstResult
    }

    /**
     * A refresh asked for by the screen (pull, retry of a failed refresh), or by the background loading after its
     * first load failed ([notify] false: it goes on by itself).
     */
    suspend fun refresh(size: Int, notify: Boolean = true): AppResult<Boolean> = lock.withLock {
        firstDone = true
        refreshLocked(size).also { firstResult = it }
    }.also { if (notify && it is AppResult.Success) onRefreshed() }

    private suspend fun refreshLocked(size: Int): AppResult<Boolean> =
        loadPart(index = 0, offset = 0, position = 0, size = size).also {
            if (it is AppResult.Success) loader.restart(serverId, parts.drop(1).map { part -> part.key })
        }

    suspend fun loadNext(size: Int): AppResult<Boolean> = lock.withLock {
        val next = parts.withIndex().firstNotNullOfOrNull { (index, part) ->
            val fetch = pages.fetch(serverId, part.key)
            when {
                // Never fetched, or restarted by a refresh: its first part replaces what it holds.
                fetch == null || (!fetch.endReached && fetch.nextOffset == 0) -> Next(index, offset = 0, position = 0)
                !fetch.endReached -> Next(index, fetch.nextOffset, loader.nextPosition(serverId, part.key))
                else -> null
            }
        }
        if (next == null) AppResult.Success(true) else loadPart(next.index, next.offset, next.position, size)
    }

    /** The part a load goes on with, where the server list goes on and where its rows go in the list. */
    private class Next(val index: Int, val offset: Int, val position: Int)

    private suspend fun loadPart(index: Int, offset: Int, position: Int, size: Int): AppResult<Boolean> =
        when (val result = loader.load(serverId, parts[index], offset, position, size)) {
            is AppResult.Success -> AppResult.Success(result.value && index == parts.lastIndex)
            is AppResult.Failure -> result
        }
}

/**
 * True when a list must ask the server again: its [first] part was never fetched or was fetched more than 15 minutes
 * ago, and the network is there. Shared by the first load and by [LibraryRepository.isStale], so they never drift.
 */
internal suspend fun firstPartNeedsLoad(
    pages: PageDao,
    serverId: String,
    first: SourcePart,
    connectivity: ConnectivityMonitor,
    clock: Clock
): Boolean {
    val fetch = pages.fetch(serverId, first.key)
    val fresh = fetch != null && clock.nowEpochMillis() - fetch.fetchedAt <= PageRefresher.MAX_AGE_MILLIS
    return !fresh && connectivity.isOnline()
}
