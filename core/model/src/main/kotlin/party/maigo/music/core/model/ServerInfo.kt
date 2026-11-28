package party.maigo.music.core.model

/**
 * Identity reported by a server during the connection check.
 */
data class ServerInfo(
    val serverType: String?,
    val serverVersion: String?,
    val apiVersion: String,
    val openSubsonic: Boolean
)
