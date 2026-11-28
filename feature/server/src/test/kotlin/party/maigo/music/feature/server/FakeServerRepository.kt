package party.maigo.music.feature.server

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.data.server.ValidatedServer
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.model.ServerType

class FakeServerRepository : ServerRepository {
    var validateResult: AppResult<ValidatedServer> = AppResult.Success(validated())
    var addResult: AppResult<Server>? = null

    /** When set, `validate` suspends until it completes. */
    var validateGate: CompletableDeferred<Unit>? = null
    var addGate: CompletableDeferred<Unit>? = null

    /** Decides the cleartext consent; the default mimics the real rule on a plain `http://` address. */
    var needsConsent: (String) -> Boolean = { it.trim().startsWith("http://", ignoreCase = true) }
    val consentCalls = mutableListOf<String>()

    val validateCalls = mutableListOf<Triple<String, String, String>>()
    val addCalls = mutableListOf<String>()

    override fun observeCurrentServer(): Flow<ServerState> = flowOf(ServerState.None)

    override suspend fun needsCleartextConsent(baseUrl: String): Boolean {
        consentCalls += baseUrl
        return needsConsent(baseUrl)
    }

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> =
        error("credentials() is not used by the add-server flow")

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> {
        validateCalls += Triple(baseUrl, username, password)
        validateGate?.await()
        return validateResult
    }

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> {
        addCalls += name
        addGate?.await()
        return addResult ?: AppResult.Success(
            Server("id", name, ServerType.OPEN_SUBSONIC, validated.info.serverType, null, "1.16.1", true)
        )
    }

    override suspend fun signOut(serverId: String): AppResult<Unit> =
        error("signOut() is not used by the add-server flow")

    companion object {
        fun validated(serverType: String? = "navidrome", serverVersion: String? = "0.58.0") = ValidatedServer(
            credentials = ServerCredentials("https://music.example.org", "minami", "secret"),
            info = ServerInfo(serverType, serverVersion, "1.16.1", true)
        )
    }
}
