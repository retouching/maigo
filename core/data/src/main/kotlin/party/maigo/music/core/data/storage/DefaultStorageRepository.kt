package party.maigo.music.core.data.storage

import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.data.reset.CoverCacheCleaner
import party.maigo.music.core.database.dao.StorageDao
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.settings.StorageUsage

/**
 * Clearing is one database transaction ([StorageDao.clearCatalog]), so it cannot leave a page stamp without its
 * entries. A refresh in flight while it runs writes its page whole (rows, entries and stamp in one transaction) before
 * or after it: after, the page is simply cached again. The `OutboxFlusher` only reads and settles the `outbox` lines,
 * which the clearing keeps.
 */
class DefaultStorageRepository @Inject constructor(
    private val dao: StorageDao,
    private val coverCache: CoverCacheCleaner,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) : StorageRepository {
    override suspend fun usage(): AppResult<StorageUsage> = withContext(dispatchers.io) {
        try {
            AppResult.Success(StorageUsage(coverCache.sizeBytes(), dao.usedBytes()))
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            AppResult.Failure(e.toStorageError())
        }
    }

    override suspend fun clearCache(serverId: String): AppResult<Unit> = withContext(dispatchers.io + NonCancellable) {
        try {
            dao.clearCatalog(serverId)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            return@withContext AppResult.Failure(e.toStorageError())
        }
        try {
            coverCache.clear()
            AppResult.Success(Unit)
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            // The type only: the message of a file error can hold a path.
            logger.error(TAG, "Cannot clear the cover cache (${e::class.java.simpleName})")
            AppResult.Failure(DomainError.StorageError)
        }
    }

    private companion object {
        const val TAG = "StorageRepository"
    }
}
