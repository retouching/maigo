package party.maigo.music.core.data.server

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials

interface ServerRepository {
    /**
     * Starts with [ServerState.Loading]. Storage failures arrive as [ServerState.Failed], never as exceptions,
     * with their cause: `StorageKeyLost`, `StorageCorrupted`, `StorageFull` or `StorageError` for anything else.
     * Failed is terminal: the flow completes, so a retry must collect this flow again.
     */
    fun observeCurrentServer(): Flow<ServerState>

    suspend fun credentials(serverId: String): AppResult<ServerCredentials>

    /**
     * True when the address as typed normalizes to plain `http://`: the user must consent before the
     * credentials hash is sent in clear text. Single source of that decision. Runs off the main thread.
     */
    suspend fun needsCleartextConsent(baseUrl: String): Boolean

    /**
     * Normalizes the URL, checks connectivity, then pings the server. Stores nothing. When the server only
     * redirected to the https form of the same address, the returned credentials hold that https URL.
     */
    suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer>

    /** Stores the credentials, then the server row. Rolls the credentials back when the row fails. */
    suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server>

    /**
     * Forgets a server whose credentials the server rejected, with everything kept for it. Order, so a failure
     * on the way never leaves a server shown as valid without its credentials: the row (its cache goes by
     * cascade) first, then the known origin, the credentials, and last the cover credentials and the cover
     * cache. A failure on the row changes nothing. Once the row is gone the result is a success: a later
     * failure does not stop the remaining steps, it is logged, and leftover credentials are purged at the next
     * start.
     */
    suspend fun signOut(serverId: String): AppResult<Unit>
}
