package party.maigo.music.core.data.reset

import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.data.cover.CoverArtUrls
import party.maigo.music.core.data.library.LibraryPreferences
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.network.KnownServerOrigins

/**
 * Deletes the database before the secrets: if clearing the secrets fails, the old key simply keys a new,
 * empty database. The reverse order could leave a database file without its key, a lost key again. The
 * database is deleted once more after the secrets, in case a query recreated it in between. The work is
 * not cancellable, so a reset never stops halfway. The cached credentials are dropped first, and again once the
 * database and the secrets are gone; the cover caches follow, so no cover of the old server outlives the reset. The
 * library preferences go last: a failure there leaves no cover behind.
 */
class DefaultAppDataResetter
@Suppress("LongParameterList")
@Inject
constructor(
    private val holder: MaigoDatabaseHolder,
    private val secretStore: SecretStore,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger,
    private val origins: KnownServerOrigins,
    private val coverCache: CoverCacheCleaner,
    private val coverUrls: CoverArtUrls,
    private val reachability: ServerReachability,
    private val libraryPreferences: LibraryPreferences
) : AppDataResetter {
    override suspend fun reset(): AppResult<Unit> = withContext(dispatchers.io + NonCancellable) {
        try {
            // No saved server survives a reset, even a partial one: the full User-Agent stops at once.
            origins.clearSaved()
            reachability.clear()
            // Cached credentials go first too: they must not sign URLs even if a later step fails.
            coverUrls.clear()
            if (holder.closeAndDeleteFiles()) {
                secretStore.clear()
                // A query made meanwhile recreated a database keyed by the deleted key: remove it too.
                if (holder.closeAndDeleteFiles()) {
                    // Again: a cover requested since the first clear may have read the credentials before the
                    // secrets were removed. The covers go before the preferences, which may fail.
                    coverUrls.clear()
                    coverCache.clear()
                    libraryPreferences.clear()
                    AppResult.Success(Unit)
                } else {
                    logger.error(TAG, "Cannot delete the database files")
                    AppResult.Failure(DomainError.StorageError)
                }
            } else {
                logger.error(TAG, "Cannot delete the database files")
                AppResult.Failure(DomainError.StorageError)
            }
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            rethrowCancellation(e)
            // The exception type only: storage messages can carry paths.
            logger.error(TAG, "Cannot reset the app data (${e::class.java.simpleName})")
            AppResult.Failure(DomainError.StorageError)
        } finally {
            // Whatever the outcome: a call still in flight may have reported on the old server meanwhile.
            reachability.clear()
        }
    }

    private fun rethrowCancellation(e: Exception) {
        if (e is CancellationException) throw e
    }

    private companion object {
        const val TAG = "AppDataResetter"
    }
}
