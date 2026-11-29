package party.maigo.music.feature.library.navigation

import kotlinx.serialization.Serializable
import party.maigo.music.core.model.library.Decade

/**
 * The library tab. A [genre] (a server genre name: never log it) or a [decade] (`Decade.key`), set by the home,
 * replaces the current filters and opens the Albums list; both null keep the tab as it was.
 */
@Serializable
data class LibraryDestination(val genre: String? = null, val decade: String? = null) {
    companion object {
        /** The library filtered on [genre] or [decade], as a genre tile, « See all » or a decade card asks. */
        fun of(genre: String?, decade: Decade?) = LibraryDestination(genre = genre, decade = decade?.key)
    }
}
