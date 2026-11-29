package party.maigo.music.core.data.library

import androidx.paging.PagingData
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.library.Genre
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibraryItem
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab

/** Where a library list reads from: the rows its server lists hold ([Remote]), or the whole cache ([Cache]). */
enum class LibraryMode { Remote, Cache }

/**
 * What the screen shows around a list. [complete]: every part was loaded to its end (always true in
 * [LibraryMode.Cache]).
 * [sortApplied]: false while a source the server does not sort is still loading and shows in arrival order (the thin
 * loading bar); unfiltered albums follow the server's sort and are always sorted. [count]: the rows the list reads,
 * with the same statement as the list (the « N … saved on the device » footer). [failure]: why the background loading
 * of an incomplete source stopped (null while it loads, once it ends, or before it starts); it stays until a new load
 * starts ([LibraryRepository.resume], a return of the connection, a new collection of the list).
 */
data class LibraryListState(
    val mode: LibraryMode,
    val complete: Boolean,
    val sortApplied: Boolean,
    val count: Int,
    val failure: DomainError? = null
)

/**
 * The library tab's lists, read from Room page by page while a `RemoteMediator` loads them from the server.
 *
 * An empty filtered list is « No results » (the pager reached its end with no item while
 * [LibraryFilters.isActive]); an empty library is [observeIsEmptyLibrary]. Offline, a load fails with
 * `LibraryLoadException(NetworkUnavailable)`: the screen shows it as the offline footer and calls `retry()` (never
 * `refresh()`) when the connection comes back.
 */
interface LibraryRepository {
    /**
     * The rows of [tab] in [sort] with [filters] (a sort or a filter the tab does not offer is dropped). With a network
     * (even when the server is unreachable, so a pull can ask it again), or once the list was loaded, the rows its
     * server lists hold, loaded by pages of 50 (20 ahead); with no connection and nothing loaded for that list, the
     * whole cache of the server, with no call. A source the server does not sort shows in arrival order and loads to
     * its end in the background while collected, then shows in [sort] (a new `PagingData`). The collector must
     * `cachedIn` its scope.
     */
    fun pages(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Flow<PagingData<LibraryItem>>

    /** The mode, completeness, sort state and row count of the list [pages] gives for the same arguments. */
    fun observeListState(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters
    ): Flow<LibraryListState>

    /**
     * True when the list [pages] gives for the same arguments should be loaded again: its first part was never
     * fetched or is more than 15 minutes old, and the network is there (so a list read from the cache only is never
     * stale). The screen asks it when it comes back and refreshes the list when true.
     */
    suspend fun isStale(serverId: String, tab: LibraryTab, sort: LibrarySort, filters: LibraryFilters): Boolean

    /**
     * Starts again the background loading of the list [pages] gives for the same arguments, after it stopped on a
     * failure (« Retry » of the notification). Nothing happens when the list is not collected or not loading.
     */
    fun resume(serverId: String, tab: LibraryTab, sort: LibrarySort, filters: LibraryFilters)

    /** The genres of the server, most albums first, then by name. */
    fun observeGenres(serverId: String): Flow<List<Genre>>

    /** Fetches `getGenres` unless it was fetched less than 15 minutes ago (or [force]). */
    suspend fun refreshGenres(serverId: String, force: Boolean): AppResult<Unit>

    /** True once the server answered that it has no album at all (« Library empty »). */
    fun observeIsEmptyLibrary(serverId: String): Flow<Boolean>
}
