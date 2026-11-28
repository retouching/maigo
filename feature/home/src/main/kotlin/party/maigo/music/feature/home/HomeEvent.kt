package party.maigo.music.feature.home

/** One-shot events of the home, consumed once by the route. */
sealed interface HomeEvent {
    /**
     * The server rejected the credentials and was forgotten: the route opens the add-server screen with the [address]
     * and the [username] it had (empty when they could not be read). Neither is ever stored, logged or printed.
     */
    class SignedOut(val address: String, val username: String) : HomeEvent {
        override fun equals(other: Any?) = other is SignedOut && address == other.address && username == other.username

        override fun hashCode() = 31 * address.hashCode() + username.hashCode()

        override fun toString() = "SignedOut"
    }
}
