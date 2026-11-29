package party.maigo.music.core.data.settings

import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.settings.SettingsServer
import party.maigo.music.core.model.settings.brandOf

class DefaultSettingsRepository @Inject constructor(
    private val servers: ServerRepository,
    private val appInfo: AppInfo
) : SettingsRepository {
    override fun observeServer(): Flow<SettingsServer?> = servers.observeCurrentServer()
        .map { state -> (state as? ServerState.Present)?.let { toSettings(it.server) } }
        .distinctUntilChanged()

    override fun appVersion(): String = appInfo.versionName

    private suspend fun toSettings(server: Server): SettingsServer {
        val credentials = (servers.credentials(server.id) as? AppResult.Success)?.value
        return SettingsServer(
            id = server.id,
            name = server.name,
            brand = brandOf(server),
            typeLabel = server.serverType,
            version = server.serverVersion,
            address = credentials?.baseUrl.orEmpty(),
            username = credentials?.username.orEmpty()
        )
    }
}
