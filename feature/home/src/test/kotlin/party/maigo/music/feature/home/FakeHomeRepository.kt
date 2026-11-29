package party.maigo.music.feature.home

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.home.HomeRepository
import party.maigo.music.core.model.home.HomeContent

/** A refresh as the view model asked for it. */
data class RefreshCall(val serverId: String, val force: Boolean)

class FakeHomeRepository(initial: HomeContent = emptyCache()) : HomeRepository {
    val content = MutableStateFlow(initial)
    val observed = CopyOnWriteArrayList<String>()
    val calls = CopyOnWriteArrayList<RefreshCall>()

    /** What the next refreshes answer. Each call takes the first entry, the last one repeats. */
    var results: MutableList<AppResult<Unit>> = mutableListOf(AppResult.Success(Unit))

    /** When set, `refresh` suspends until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    /** Runs once a refresh is answered, to simulate the cache being written. */
    var onRefreshed: (AppResult<Unit>) -> Unit = {}

    override fun observeHome(serverId: String): Flow<HomeContent> {
        observed += serverId
        return content
    }

    override suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit> {
        calls += RefreshCall(serverId, force)
        gate?.await()
        val result = if (results.size > 1) results.removeAt(0) else results.first()
        onRefreshed(result)
        return result
    }

    companion object {
        fun emptyCache() = HomeContent(
            tiles = emptyList(),
            categoryTiles = emptyList(),
            quickPicks = emptyList(),
            recent = emptyList(),
            latestFromTopArtists = emptyList(),
            newest = emptyList(),
            random = emptyList(),
            artists = emptyList(),
            genreRows = emptyList(),
            isEmptyCache = true
        )
    }
}
