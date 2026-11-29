package party.maigo.music.core.data.settings

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.model.settings.SettingsServer

/** What the settings screen shows about the server and the app. */
interface SettingsRepository {
    /**
     * The current server with its address and username (read from the saved credentials, never logged), or null
     * while there is none or while it loads. A server whose credentials cannot be read is still emitted, with a blank
     * address and username.
     */
    fun observeServer(): Flow<SettingsServer?>

    /** The version name of the app. */
    fun appVersion(): String
}
