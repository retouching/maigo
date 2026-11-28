package party.maigo.music.core.model

/**
 * Domain-level error hierarchy shared across layers without leaking transport or storage internals.
 */
sealed interface DomainError {
    data object NetworkUnavailable : DomainError

    data object Unauthorized : DomainError

    data object NotFound : DomainError

    data class ServerError(val code: Int? = null) : DomainError

    data object StorageError : DomainError

    data object InvalidConfig : DomainError

    data object InvalidUrl : DomainError

    data object Unreachable : DomainError

    data object UntrustedCertificate : DomainError

    data object UnsupportedServer : DomainError

    /** The server runs an API older than the client supports (Subsonic code 30). */
    data object ServerTooOld : DomainError

    data object Timeout : DomainError
}
