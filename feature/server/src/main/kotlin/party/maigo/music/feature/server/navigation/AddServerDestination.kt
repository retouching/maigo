package party.maigo.music.feature.server.navigation

import kotlinx.serialization.Serializable

/**
 * The add-server screen. [address] and [username] prefill the form and [credentialsRejected] shows the
 * credentials error: set when a server rejected the saved credentials and was forgotten. They travel as
 * navigation arguments, which maigo keeps only in memory and in the saved instance state of the navigation (no store
 * of its own, no log), and the password is never part of them.
 */
@Serializable
data class AddServerDestination(
    val address: String? = null,
    val username: String? = null,
    val credentialsRejected: Boolean = false
) {
    override fun toString() = "AddServerDestination"
}
