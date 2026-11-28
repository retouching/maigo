package party.maigo.music.feature.server

import androidx.annotation.StringRes
import party.maigo.music.core.model.DomainError

/** User-facing message for an error raised by the add-server flow. */
@StringRes
internal fun DomainError.messageRes(): Int = when (this) {
    DomainError.InvalidUrl -> R.string.add_server_error_invalid_url
    DomainError.NetworkUnavailable -> R.string.add_server_error_no_network
    DomainError.Unreachable, DomainError.Timeout -> R.string.add_server_error_unreachable
    DomainError.UntrustedCertificate -> R.string.add_server_error_certificate
    DomainError.Unauthorized -> R.string.add_server_error_credentials
    DomainError.StorageError,
    DomainError.StorageKeyLost,
    DomainError.StorageCorrupted,
    DomainError.StorageFull -> R.string.add_server_error_storage
    DomainError.InvalidConfig -> R.string.add_server_error_name
    DomainError.UnsupportedServer -> R.string.add_server_error_unsupported
    DomainError.RedirectNotFollowed -> R.string.add_server_error_redirect
    DomainError.ServerTooOld -> R.string.add_server_error_too_old
    DomainError.NotFound, DomainError.Forbidden, is DomainError.ServerError -> R.string.add_server_error_server
}
