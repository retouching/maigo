package party.maigo.music.fakes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.onSubscription
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.data.server.ValidatedServer
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerType

/**
 * [ServerRepository] whose current-server flow is driven by the test through [emit]. Every collection is
 * counted in [observations], so a test can check that a retry collects again.
 */
class FakeServerRepository : ServerRepository {
    private val states = MutableSharedFlow<ServerState>(replay = 0, extraBufferCapacity = 16)

    var observations = 0
        private set

    val credentialCalls = mutableListOf<String>()
    var credentialsResult: AppResult<ServerCredentials> =
        AppResult.Success(ServerCredentials("https://music.example.org:4533/navidrome", "minami", "secret"))

    suspend fun emit(state: ServerState) = states.emit(state)

    override fun observeCurrentServer(): Flow<ServerState> = states.onSubscription {
        observations++
        emit(ServerState.Loading)
    }

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> {
        credentialCalls += serverId
        return credentialsResult
    }

    override suspend fun needsCleartextConsent(baseUrl: String): Boolean = false

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> =
        AppResult.Failure(DomainError.InvalidConfig)

    var signOutResult: AppResult<Unit> = AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun signOut(serverId: String): AppResult<Unit> = signOutResult

    companion object {
        fun server(name: String = "Home", serverType: String? = "navidrome", version: String? = "0.58.0") =
            Server("s1", name, ServerType.OPEN_SUBSONIC, serverType, version, "1.16.1", true)
    }
}
