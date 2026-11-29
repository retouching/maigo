package party.maigo.music.core.data.fakes

import java.util.concurrent.atomic.AtomicInteger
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

/** [ServerRepository] that only serves credentials, counting the reads; every other call is unsupported. */
class FakeCredentialsServerRepository : ServerRepository {
    private val reads = AtomicInteger()

    val credentialReads: Int get() = reads.get()

    @Volatile
    var result: AppResult<ServerCredentials> =
        AppResult.Success(ServerCredentials("https://host.example", "user", "pass"))

    /** When set, [credentials] suspends until it completes. */
    @Volatile
    var gate: CompletableDeferred<Unit>? = null

    /** What [observeCurrentServer] emits. */
    @Volatile
    var states: Flow<ServerState> = emptyFlow()

    override fun observeCurrentServer(): Flow<ServerState> = states

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> {
        reads.incrementAndGet()
        gate?.await()
        return result
    }

    override suspend fun needsCleartextConsent(baseUrl: String): Boolean = false

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun signOut(serverId: String): AppResult<Unit> = AppResult.Failure(DomainError.InvalidConfig)
}
