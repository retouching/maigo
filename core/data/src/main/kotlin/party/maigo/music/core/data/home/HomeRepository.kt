package party.maigo.music.core.data.home

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.home.HomeContent

interface HomeRepository {
    /** The cached home of [serverId]. Reads Room only and re-emits when a refresh writes. */
    fun observeHome(serverId: String): Flow<HomeContent>

    /**
     * Fetches the album lists, the quick picks, the favorites, the genres and the artists, then writes them in one
     * transaction.
     * Without [force] nothing happens while the cache is fresh. Offline answers `NetworkUnavailable` with no call.
     * Any failure writes nothing and returns the first error.
     */
    suspend fun refresh(serverId: String, force: Boolean): AppResult<Unit>
}
