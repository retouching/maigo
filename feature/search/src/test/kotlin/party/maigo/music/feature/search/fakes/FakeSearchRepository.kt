package party.maigo.music.feature.search.fakes

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.search.SearchRepository
import party.maigo.music.core.model.search.RecentSearch
import party.maigo.music.core.model.search.SearchResults

/**
 * Answers like the real repository: the cache at once with the server pending, then, after [SERVER_DELAY_MILLIS],
 * the full answer. A collection cancelled before the delay never completes.
 */
class FakeSearchRepository : SearchRepository {
    /** What each query answers; an unknown query answers nothing. */
    val answers = mutableMapOf<String, SearchResults>()
    val started = CopyOnWriteArrayList<String>()
    val completed = CopyOnWriteArrayList<String>()
    val recorded = CopyOnWriteArrayList<Pair<String, String>>()
    val deleted = CopyOnWriteArrayList<Pair<String, String>>()
    val cleared = CopyOnWriteArrayList<String>()

    /** While true a query never answers (not even the cache), to look at the state before its first answer. */
    var hold = false
    val recents = MutableStateFlow<List<RecentSearch>>(emptyList())

    override fun results(serverId: String, query: String): Flow<SearchResults> = flow {
        started += query
        if (hold) awaitCancellation()
        val answer = answers[query] ?: SearchResults.Empty
        emit(answer.copy(isServerPending = true))
        delay(SERVER_DELAY_MILLIS)
        completed += query
        emit(answer.copy(isServerPending = false))
    }

    override fun observeRecent(serverId: String): Flow<List<RecentSearch>> = recents.map { it }

    override suspend fun record(serverId: String, query: String): AppResult<Unit> {
        recorded += serverId to query
        return AppResult.Success(Unit)
    }

    override suspend fun deleteRecent(serverId: String, query: String): AppResult<Unit> {
        deleted += serverId to query
        return AppResult.Success(Unit)
    }

    override suspend fun clearRecent(serverId: String): AppResult<Unit> {
        cleared += serverId
        return AppResult.Success(Unit)
    }

    companion object {
        const val SERVER_DELAY_MILLIS = 300L
    }
}
