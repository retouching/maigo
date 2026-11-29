package party.maigo.music.core.data.fakes

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.data.server.ValidatedServer
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials

/**
 * [ServerRepository] that serves credentials and records sign-outs, in call order ([log]: `credentials:<id>`,
 * `signOut:<id>`). A successful sign-out makes the credentials unreadable, as the real eraser does.
 */
class FakeSessionServerRepository : ServerRepository {
    val log = CopyOnWriteArrayList<String>()

    @Volatile
    var credentialsResult: AppResult<ServerCredentials> =
        AppResult.Success(ServerCredentials("https://music.example.org", "alice", "secret"))

    @Volatile
    var signOutResult: AppResult<Unit> = AppResult.Success(Unit)

    /** When set, [signOut] suspends until it completes. */
    @Volatile
    var signOutGate: CompletableDeferred<Unit>? = null

    /** When set, [credentials] suspends until it completes. */
    @Volatile
    var credentialsGate: CompletableDeferred<Unit>? = null

    val signOutCalls: List<String> get() = log.filter { it.startsWith("signOut:") }.map { it.removePrefix("signOut:") }

    val credentialReads: Int get() = log.count { it.startsWith("credentials:") }

    override fun observeCurrentServer(): Flow<ServerState> = emptyFlow()

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> {
        log += "credentials:$serverId"
        credentialsGate?.await()
        return credentialsResult
    }

    override suspend fun needsCleartextConsent(baseUrl: String): Boolean = false

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun signOut(serverId: String): AppResult<Unit> {
        log += "signOut:$serverId"
        signOutGate?.await()
        val result = signOutResult
        if (result is AppResult.Success) credentialsResult = AppResult.Failure(DomainError.StorageError)
        return result
    }
}
