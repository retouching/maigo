package party.maigo.music.feature.library.navigation

import kotlinx.serialization.Serializable

/** The album page of album [id] on the current server. The id is a server id: never log it. */
@Serializable
data class AlbumDestination(val id: String)
