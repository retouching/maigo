package party.maigo.music.core.data.library

import androidx.paging.ExperimentalPagingApi
import androidx.paging.LoadType
import androidx.paging.PagingState
import androidx.paging.RemoteMediator
import party.maigo.music.core.common.AppResult

/**
 * Loads one library list from the server into Room through its [list], the screen reading Room only. PREPEND never
 * loads. Errors come back as [LibraryLoadException]; `PageRefresher` already reported a network failure to the
 * reachability and sent rejected credentials to the session. Offline, REFRESH and APPEND fail with
 * `NetworkUnavailable` and no call: the screen calls `retry()` when the network comes back, which goes on from where
 * the list stopped (a `refresh()` would replace the first part and drop what was scrolled).
 */
@OptIn(ExperimentalPagingApi::class)
internal class LibraryRemoteMediator<R : Any>(private val list: LibraryListLoader) : RemoteMediator<Int, R>() {
    /** True between a launching [initialize] and the REFRESH it starts. */
    @Volatile
    private var initialRefresh = false

    override suspend fun initialize(): InitializeAction = if (list.needsFirstLoad()) {
        initialRefresh = true
        InitializeAction.LAUNCH_INITIAL_REFRESH
    } else {
        InitializeAction.SKIP_INITIAL_REFRESH
    }

    override suspend fun load(loadType: LoadType, state: PagingState<Int, R>): MediatorResult {
        val size = state.config.pageSize
        val result = when (loadType) {
            LoadType.PREPEND -> return MediatorResult.Success(endOfPaginationReached = true)
            LoadType.REFRESH -> if (initialRefresh) {
                initialRefresh = false
                // The background loading may have run the first load already: its result, failure included.
                list.firstLoad(size) ?: AppResult.Success(false)
            } else {
                list.refresh(size)
            }
            LoadType.APPEND -> list.loadNext(size)
        }
        return when (result) {
            is AppResult.Success -> MediatorResult.Success(endOfPaginationReached = result.value)
            is AppResult.Failure -> MediatorResult.Error(LibraryLoadException(result.error))
        }
    }
}
