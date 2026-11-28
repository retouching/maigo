package party.maigo.music.core.network

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo

/**
 * Backend abstraction: everything the app needs from a music server.
 */
interface MusicProvider {
    /** Checks that the server answers and the credentials are accepted. */
    suspend fun ping(credentials: ServerCredentials): AppResult<ServerInfo>
}
