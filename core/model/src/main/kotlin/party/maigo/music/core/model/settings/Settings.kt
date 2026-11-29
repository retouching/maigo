package party.maigo.music.core.model.settings

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.Server

/** The server families the settings screen draws a logo for. Anything else is [Unknown]. */
enum class ServerBrand {
    Navidrome,
    Subsonic,
    Gonic,
    Unknown
}

/**
 * The brand of [server], from the type it reported at the connection check: `navidrome` and `gonic` are their own
 * brands, `subsonic` is Subsonic, and so is a server that reported no type (or a blank one) and no OpenSubsonic
 * support (the original Subsonic answers with neither). Every other type (Airsonic…), or an OpenSubsonic server
 * without a type, is [ServerBrand.Unknown].
 */
fun brandOf(server: Server): ServerBrand = when (server.serverType?.trim()?.lowercase()?.ifEmpty { null }) {
    "navidrome" -> ServerBrand.Navidrome
    "gonic" -> ServerBrand.Gonic
    "subsonic" -> ServerBrand.Subsonic
    null -> if (server.openSubsonic) ServerBrand.Unknown else ServerBrand.Subsonic
    else -> ServerBrand.Unknown
}

/** What the cache takes on the device, in bytes: the cover images and the encrypted database. */
@Immutable
data class StorageUsage(val coversBytes: Long, val dataBytes: Long) {
    val totalBytes: Long get() = coversBytes + dataBytes
}

/**
 * The server as the settings screen shows it, under its [id] (what clearing the cache and signing out need).
 * [typeLabel] is the type the server reported (null when it reported none) and [version] its version. [address] and
 * [username] are read from the saved credentials: never log them.
 */
@Immutable
data class SettingsServer(
    val id: String,
    val name: String,
    val brand: ServerBrand,
    val typeLabel: String?,
    val version: String?,
    val address: String,
    val username: String
) {
    override fun toString(): String = "SettingsServer(brand=$brand)"
}
