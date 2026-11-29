package party.maigo.music.core.data.session

/** A server was forgotten: the navigation opens the add-server screen. Consumed once. */
sealed interface SessionEvent {
    /**
     * The server rejected the saved credentials and was forgotten: the add-server form opens with the [address] and
     * the [username] it had (empty when they could not be read) and the credentials error. Neither is ever stored,
     * logged or printed, so [toString] leaves them out.
     */
    class CredentialsRejected(val address: String, val username: String) : SessionEvent {
        override fun equals(other: Any?) =
            other is CredentialsRejected && address == other.address && username == other.username

        override fun hashCode() = 31 * address.hashCode() + username.hashCode()

        override fun toString() = "CredentialsRejected"
    }

    /** The server was signed out on purpose (settings): the add-server form opens empty. */
    data object SignedOut : SessionEvent
}
