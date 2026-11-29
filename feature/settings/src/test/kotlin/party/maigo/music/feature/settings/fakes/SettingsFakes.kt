package party.maigo.music.feature.settings.fakes

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.data.server.ValidatedServer
import party.maigo.music.core.data.settings.SettingsRepository
import party.maigo.music.core.data.storage.StorageRepository
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.settings.ServerBrand
import party.maigo.music.core.model.settings.SettingsServer
import party.maigo.music.core.model.settings.StorageUsage

/** Invented server data only. */
object SettingsFixtures {
    fun server(
        brand: ServerBrand = ServerBrand.Navidrome,
        typeLabel: String? = "navidrome",
        version: String? = "0.58",
        address: String = "https://musique.example.org",
        username: String = "alice"
    ) = SettingsServer("srv", "Salon", brand, typeLabel, version, address, username)
}

class FakeSettingsRepository(initial: SettingsServer? = SettingsFixtures.server()) : SettingsRepository {
    val server = MutableStateFlow(initial)

    override fun observeServer(): Flow<SettingsServer?> = server

    override fun appVersion(): String = "0.4.0"
}

/** Answers [usageResult] and [clearResult]; [clearGate] holds a clearing until completed. Records the calls. */
class FakeStorageRepository : StorageRepository {
    var usageResult: AppResult<StorageUsage> = AppResult.Success(StorageUsage(184_000_000L, 42_000_000L))
    var clearResult: AppResult<Unit> = AppResult.Success(Unit)
    var clearGate: CompletableDeferred<Unit>? = null
    var usageCalls = 0
    val cleared = mutableListOf<String>()

    override suspend fun usage(): AppResult<StorageUsage> {
        usageCalls++
        return usageResult
    }

    override suspend fun clearCache(serverId: String): AppResult<Unit> {
        cleared += serverId
        clearGate?.await()
        return clearResult
    }
}

/** The server repository behind a real `SessionEvents`: records sign-outs and answers [signOutResult]. */
class FakeServerRepository : ServerRepository {
    var signOutResult: AppResult<Unit> = AppResult.Success(Unit)
    val signedOut = mutableListOf<String>()

    override fun observeCurrentServer(): Flow<ServerState> = MutableStateFlow(ServerState.None)

    override suspend fun credentials(serverId: String): AppResult<ServerCredentials> =
        AppResult.Failure(DomainError.InvalidConfig)

    override suspend fun needsCleartextConsent(baseUrl: String): Boolean = error("not used by the settings")

    override suspend fun validate(baseUrl: String, username: String, password: String): AppResult<ValidatedServer> =
        error("not used by the settings")

    override suspend fun addServer(validated: ValidatedServer, name: String): AppResult<Server> =
        error("not used by the settings")

    override suspend fun signOut(serverId: String): AppResult<Unit> {
        signedOut += serverId
        return signOutResult
    }
}
