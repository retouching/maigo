package party.maigo.music.core.data.storage

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.settings.StorageUsage

/** The storage the cache takes and its clearing, for the settings screen. */
interface StorageRepository {
    /** The bytes the cover cache and the database use. Runs off the main thread; a failure is a storage error. */
    suspend fun usage(): AppResult<StorageUsage>

    /**
     * Deletes the cached catalog and pages of [serverId], then the cover caches. The server, the pins, the pending
     * favorites and the recent searches stay. Not cancellable: the clearing never stops halfway. A failure of the
     * database leaves the covers alone.
     */
    suspend fun clearCache(serverId: String): AppResult<Unit>
}
