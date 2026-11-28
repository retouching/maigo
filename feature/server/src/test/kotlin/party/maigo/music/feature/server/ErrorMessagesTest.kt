package party.maigo.music.feature.server

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.DomainError

class ErrorMessagesTest {
    @Test
    fun `every domain error maps to its message`() {
        val expected = mapOf(
            DomainError.InvalidUrl to R.string.add_server_error_invalid_url,
            DomainError.NetworkUnavailable to R.string.add_server_error_no_network,
            DomainError.Unreachable to R.string.add_server_error_unreachable,
            DomainError.Timeout to R.string.add_server_error_unreachable,
            DomainError.UntrustedCertificate to R.string.add_server_error_certificate,
            DomainError.Unauthorized to R.string.add_server_error_credentials,
            DomainError.StorageError to R.string.add_server_error_storage,
            DomainError.StorageKeyLost to R.string.add_server_error_storage,
            DomainError.StorageCorrupted to R.string.add_server_error_storage,
            DomainError.StorageFull to R.string.add_server_error_storage,
            DomainError.InvalidConfig to R.string.add_server_error_name,
            DomainError.UnsupportedServer to R.string.add_server_error_unsupported,
            DomainError.RedirectNotFollowed to R.string.add_server_error_redirect,
            DomainError.ServerTooOld to R.string.add_server_error_too_old,
            DomainError.NotFound to R.string.add_server_error_server,
            DomainError.Forbidden to R.string.add_server_error_server,
            DomainError.ServerError(null) to R.string.add_server_error_server,
            DomainError.ServerError(10) to R.string.add_server_error_server
        )
        for ((error, message) in expected) {
            assertEquals(message, error.messageRes(), error.toString())
        }
    }
}
