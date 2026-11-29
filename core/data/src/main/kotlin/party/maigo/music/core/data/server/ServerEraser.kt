package party.maigo.music.core.data.server

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretStore
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.network.KnownServerOrigins

/**
 * Forgets one server and everything kept for it (see [ServerRepository.signOut]). [clearCovers] forgets the cover
 * credentials in memory and empties the cover cache; it is blocking, so it runs on the io dispatcher.
 * [clearPreferences] erases the library display choices. The work is not cancellable, so a sign-out never stops
 * halfway, and nothing but the exception type is logged.
 *
 * Order: the row first (the cache of the server goes by cascade), then the known origin, the credentials, the cover
 * credentials, the cover cache and the library preferences. A server is shown as valid while its row exists, so
 * deleting the credentials first could leave a shown server that can no longer sign requests. A failure on the row
 * stops there and changes nothing. Once the row is gone the result is a success, since the server no longer exists:
 * every later step still runs, and what fails is logged. Credentials that could not be deleted are noted under
 * `signout/pending-purge` and removed by [purgeLeftovers] at the next start.
 */
internal class ServerEraser
@Suppress("LongParameterList") // the stores to erase, each its own step, and the shared helpers
constructor(
    private val dao: ServerDao,
    private val secretStore: SecretStore,
    private val origins: KnownServerOrigins,
    private val clearCovers: () -> Unit,
    private val clearPreferences: suspend () -> Unit,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) {
    suspend fun erase(serverId: String): AppResult<Unit> = withContext(dispatchers.io + NonCancellable) {
        val rowFailure = try {
            dao.delete(serverId)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
            logFailure("Cannot remove the server", e)
            e.toStorageError()
        }
        if (rowFailure != null) {
            AppResult.Failure(rowFailure)
        } else {
            origins.clearSaved()
            // The row is gone: the server no longer exists whatever fails now, so this is a success. What is left
            // behind is logged and retried: covers are emptied again by any reset, credentials at the next start.
            if (attempt("Cannot remove the credentials") { secretStore.delete(credentialsKey(serverId)) }) {
                attempt("Cannot note the credentials to purge") { pendingLock.withLock { addPending(serverId) } }
            }
            attempt("Cannot clear the covers") { clearCovers() }
            attempt("Cannot clear the library preferences") { clearPreferences() }
            AppResult.Success(Unit)
        }
    }

    /**
     * Removes the credentials of servers whose sign-out left them behind. Runs at each start of the observation of
     * the current server. Failures are logged and the ids stay pending for the next start.
     */
    suspend fun purgeLeftovers() = withContext(dispatchers.io + NonCancellable) {
        attempt("Cannot purge the leftover credentials") {
            pendingLock.withLock { purgePending() }
        }
    }

    private suspend fun purgePending() {
        val ids = pending()
        if (ids.isNotEmpty()) {
            val remaining = ids.filterNot { id ->
                try {
                    // A server whose row exists keeps its credentials: only a dead server is purged.
                    if (!dao.exists(id)) secretStore.delete(credentialsKey(id))
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
                    logFailure("Cannot remove leftover credentials", e)
                    false
                }
            }
            writePending(remaining)
        }
    }

    private suspend fun pending(): List<String> =
        secretStore.read(PENDING_KEY)?.decodeToString()?.lines()?.filter { it.isNotBlank() }.orEmpty()

    private suspend fun addPending(serverId: String) = writePending((pending() + serverId).distinct())

    private suspend fun writePending(ids: List<String>) {
        if (ids.isEmpty()) {
            secretStore.delete(PENDING_KEY)
        } else {
            secretStore.write(PENDING_KEY, ids.joinToString("\n").encodeToByteArray())
        }
    }

    /** Runs [step]; true when it failed, logged by exception type only (messages can echo secrets or paths). */
    private suspend fun attempt(message: String, step: suspend () -> Unit): Boolean = try {
        step()
        false
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        logFailure(message, e)
        true
    }

    private fun logFailure(message: String, e: Throwable) {
        logger.error("ServerEraser", "$message (${e::class.java.simpleName})")
    }

    /** Serializes the read-modify-write of the pending note: two sign-outs, or a sign-out and a purge. */
    private val pendingLock = Mutex()

    private companion object {
        /** Server ids (random, not secret) whose credentials could not be deleted, one per line. */
        const val PENDING_KEY = "signout/pending-purge"
    }
}
