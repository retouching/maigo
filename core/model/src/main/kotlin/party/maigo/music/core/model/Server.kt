package party.maigo.music.core.model

import androidx.compose.runtime.Immutable

/**
 * A configured music server. Never carries credentials or the server URL.
 */
@Immutable
data class Server(
    val id: String,
    val name: String,
    val type: ServerType,
    val serverType: String?,
    val serverVersion: String?,
    val apiVersion: String,
    val openSubsonic: Boolean
)
