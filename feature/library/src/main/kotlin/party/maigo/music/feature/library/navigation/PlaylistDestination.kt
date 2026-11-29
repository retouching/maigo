package party.maigo.music.feature.library.navigation

import kotlinx.serialization.Serializable

/** The playlist page of playlist [id] on the current server. The id is a server id: never log it. */
@Serializable
data class PlaylistDestination(val id: String)
