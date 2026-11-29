package party.maigo.music.core.data.search

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.search.RecentSearch
import party.maigo.music.core.model.search.SearchResults

/**
 * Search over the cache and the server, and the recent searches.
 *
 * [results] emits the cache at once (FTS5, best hits of each kind), then, online, from 2 characters and 300 ms after
 * the call without a new query, asks `search3` and merges the answer: cache ranks first, the server results the cache
 * lacks after them in the server order, no duplicate. It returns every kind and no filter or sort: the caller applies
 * them with [arranged], so a chip or a sort change costs no call. The debounce is the flow's own delay, so the caller
 * must switch queries with `flatMapLatest` (or `collectLatest`): the collection of a replaced query is cancelled, which
 * drops it before any call. Offline, or with the server unreachable, only the cache answers, with no call and no
 * mention. The search text is never logged. Recent searches go with the server row (sign-out, rejected credentials
 * included).
 */
interface SearchRepository {
    fun results(serverId: String, query: String): Flow<SearchResults>

    /** The ten latest searches of the server, latest first. */
    fun observeRecent(serverId: String): Flow<List<RecentSearch>>

    /** Records a search the user validated (keyboard action, or a result opened). A blank query is ignored. */
    suspend fun record(serverId: String, query: String): AppResult<Unit>

    /** Forgets the recent search that [query] spells, whatever its case and accents. */
    suspend fun deleteRecent(serverId: String, query: String): AppResult<Unit>

    suspend fun clearRecent(serverId: String): AppResult<Unit>
}
