package party.maigo.music.core.data.fakes

import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.MusicProvider

class FakeMusicProvider(
    var result: AppResult<ServerInfo> = AppResult.Success(
        ServerInfo(serverType = "navidrome", serverVersion = "0.55.0", apiVersion = "1.16.1", openSubsonic = true)
    )
) : MusicProvider {
    val pings = mutableListOf<ServerCredentials>()

    override suspend fun ping(credentials: ServerCredentials): AppResult<ServerInfo> {
        pings += credentials
        return result
    }
}
