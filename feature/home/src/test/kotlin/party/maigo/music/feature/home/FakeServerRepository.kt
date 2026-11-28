package party.maigo.music.feature.home

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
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

class FakeServerRepository(initial: ServerState = ServerState.Present(server("srv"))) : ServerRepository {
    val state = MutableStateFlow(initial)
    val credentialCalls = CopyOnWriteArrayList<String>()
    var credentialsResult: AppResult<ServerCredentials> =
        AppResult.Success(ServerCredentials("https://music.example.org", "alice", "secret"))

    override fun observeCurrentServer(): Flow<ServerState> = state

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> {
        credentialCalls += serverId
        return credentialsResult
    }

    override suspend fun needsCleartextConsent(baseUrl: String): Boolean = error("not used by the home")

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
        error("not used by the home")

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> =
        AppResult.Failure(DomainError.InvalidConfig)

    val signOutCalls = CopyOnWriteArrayList<String>()
    var signOutResult: AppResult<Unit> = AppResult.Success(Unit)

    /** When set, `signOut` suspends until it completes. */
    var signOutGate: CompletableDeferred<Unit>? = null

    override suspend fun signOut(serverId: String): AppResult<Unit> {
        signOutCalls += serverId
        signOutGate?.await()
        if (signOutResult is AppResult.Success) state.value = ServerState.None
        return signOutResult
    }

    companion object {
        fun server(id: String) =
            Server(id, "Server $id", ServerType.OPEN_SUBSONIC, "navidrome", "0.58.0", "1.16.1", true)
    }
}
