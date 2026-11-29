package party.maigo.music.feature.library.fakes

import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.map
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.library.LibraryListState
import party.maigo.music.core.data.library.LibraryMode
import party.maigo.music.core.data.library.LibraryRepository
import party.maigo.music.core.model.library.Genre
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibraryItem
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab

private val ENDED = LoadStates(LoadState.NotLoading(true), LoadState.NotLoading(true), LoadState.NotLoading(true))

/** One list the screen asked for. */
data class ListCall(val serverId: String, val tab: LibraryTab, val sort: LibrarySort, val filters: LibraryFilters)

/** Lists, list states and genres the test sets; every request is recorded. */
class FakeLibraryRepository : LibraryRepository {
    val pageCalls = CopyOnWriteArrayList<ListCall>()
    val stateCalls = CopyOnWriteArrayList<ListCall>()
    val genreRefreshes = CopyOnWriteArrayList<Pair<String, Boolean>>()
    var items: List<LibraryItem> = emptyList()
    val listState =
        MutableStateFlow(LibraryListState(LibraryMode.Remote, complete = true, sortApplied = true, count = 0))
    val genres = MutableStateFlow<List<Genre>>(emptyList())
    val emptyLibrary = MutableStateFlow(false)
    var stale = false
    val staleChecks = CopyOnWriteArrayList<ListCall>()
    val resumes = CopyOnWriteArrayList<ListCall>()

    /** Names of the threads the rows went through, once a collector reads the list. */
    val mappingThreads = CopyOnWriteArrayList<String>()

    override fun pages(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Flow<PagingData<LibraryItem>> {
        pageCalls += ListCall(serverId, tab, sort, filters)
        return flowOf(
            PagingData.from(items, ENDED).map {
                mappingThreads += Thread.currentThread().name
                it
            }
        )
    }

    override fun observeListState(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Flow<LibraryListState> {
        stateCalls += ListCall(serverId, tab, sort, filters)
        return listState
    }

    override suspend fun isStale(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Boolean {
        staleChecks += ListCall(serverId, tab, sort, filters)
        return stale
    }

    override fun resume(serverId: String, tab: LibraryTab, sort: LibrarySort, filters: LibraryFilters) {
        resumes += ListCall(serverId, tab, sort, filters)
    }

    override fun observeGenres(serverId: String): Flow<List<Genre>> = genres

    override suspend fun refreshGenres(serverId: String, force: Boolean): AppResult<Unit> {
        genreRefreshes += serverId to force
        return AppResult.Success(Unit)
    }

    override fun observeIsEmptyLibrary(serverId: String): Flow<Boolean> = emptyLibrary
}
