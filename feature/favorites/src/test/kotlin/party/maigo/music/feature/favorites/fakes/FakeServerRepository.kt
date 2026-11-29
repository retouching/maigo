package party.maigo.music.feature.favorites.fakes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.data.server.ValidatedServer
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerType

/** The current server the pages read; the other calls are not used by them. */
class FakeServerRepository(initial: ServerState = ServerState.Present(server("srv"))) : ServerRepository {
    val state = MutableStateFlow(initial)

    override fun observeCurrentServer(): Flow<ServerState> = state

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun needsCleartextConsent(baseUrl: String): Boolean = error("not used by the favorites")

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
        error("not used by the favorites")

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun signOut(serverId: String): AppResult<Unit> = error("not used by the favorites")

    companion object {
        fun server(id: String) =
            Server(id, "Server $id", ServerType.OPEN_SUBSONIC, "navidrome", "0.58.0", "1.16.1", true)
    }
}
