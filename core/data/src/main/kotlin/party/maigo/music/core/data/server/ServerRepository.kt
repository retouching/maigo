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
}
