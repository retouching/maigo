package party.maigo.music.core.data.fakes

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.PingResult

class FakeMusicProvider(
    var result: AppResult<ServerInfo> = AppResult.Success(
        ServerInfo(serverType = "navidrome", serverVersion = "0.55.0", apiVersion = "1.16.1", openSubsonic = true)
    )
) : MusicProvider {
    /** When set, the ping answers from this address, as after a redirect to https. */
    var answeringBaseUrl: String? = null

    val pings = mutableListOf<ServerCredentials>()

    override suspend fun ping(credentials: ServerCredentials): AppResult<PingResult> {
        pings += credentials
        return when (val reply = result) {
            is AppResult.Success -> AppResult.Success(PingResult(reply.value, answeringBaseUrl ?: credentials.baseUrl))
            is AppResult.Failure -> reply
        }
    }
}
