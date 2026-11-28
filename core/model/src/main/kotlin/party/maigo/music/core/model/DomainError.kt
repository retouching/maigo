package party.maigo.music.core.model

/**
 * Domain-level error hierarchy shared across layers without leaking transport or storage internals.
 */
sealed interface DomainError {
    data object NetworkUnavailable : DomainError

    /** The server rejected the username or password (Subsonic code 40): the only error that signs the server out. */
    data object Unauthorized : DomainError

    /** The account may not do this operation (Subsonic code 50): the credentials are fine. */
    data object Forbidden : DomainError

    data object NotFound : DomainError

    data class ServerError(val code: Int? = null) : DomainError

    /** Local storage failed for a reason not covered by the cases below. */
    data object StorageError : DomainError

    /** The key that encrypts the local data is gone while the data is still there. */
    data object StorageKeyLost : DomainError

    /** The local data cannot be read: damaged file, or a file that does not match its key. */
    data object StorageCorrupted : DomainError

    /** The device has no space left to open or write the local data. */
    data object StorageFull : DomainError

    data object InvalidConfig : DomainError

    data object InvalidUrl : DomainError

    data object Unreachable : DomainError

    data object UntrustedCertificate : DomainError

    data object UnsupportedServer : DomainError

    /** The server redirects somewhere other than the same address over https. */
    data object RedirectNotFollowed : DomainError

    /** The server runs an API older than the client supports (Subsonic code 30). */
    data object ServerTooOld : DomainError

    data object Timeout : DomainError
}
