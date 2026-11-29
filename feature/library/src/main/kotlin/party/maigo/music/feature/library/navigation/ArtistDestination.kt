package party.maigo.music.feature.library.navigation

import kotlinx.serialization.Serializable

/** The artist page of artist [id] on the current server. The id is a server id: never log it. */
@Serializable
data class ArtistDestination(val id: String)
