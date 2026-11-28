package party.maigo.music.core.network

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo

/**
 * Backend abstraction: everything the app needs from a music server.
 */
interface MusicProvider {
    /**
     * Checks that the server answers and the credentials are accepted. A redirect that only upgrades the
     * address to https (same host and path) is followed once; [PingResult.baseUrl] is then the https address.
     * Any other redirect fails with `RedirectNotFollowed`.
     */
    suspend fun ping(credentials: ServerCredentials): AppResult<PingResult>
}

/** A successful connection check: the server identity and the base URL that answered. */
data class PingResult(val info: ServerInfo, val baseUrl: String)
