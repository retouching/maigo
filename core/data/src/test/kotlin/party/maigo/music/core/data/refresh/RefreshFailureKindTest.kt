package party.maigo.music.core.data.refresh

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.model.DomainError

class RefreshFailureKindTest {
    private val states = ConnectivityState.entries

    @Test
    fun `no network is no connection whatever the state`() {
        states.forEach { state ->
            assertEquals(
                RefreshFailureKind.NoConnection,
                RefreshFailureKind.of(DomainError.NetworkUnavailable, state),
                "$state"
            )
        }
    }

    @Test
    fun `a server that does not answer is unreachable, unless the connection is gone`() {
        listOf(DomainError.Unreachable, DomainError.Timeout).forEach { error ->
            assertEquals(
                RefreshFailureKind.ServerUnreachable,
                RefreshFailureKind.of(error, ConnectivityState.Online),
                "$error"
            )
            assertEquals(
                RefreshFailureKind.ServerUnreachable,
                RefreshFailureKind.of(error, ConnectivityState.ServerUnreachable),
                "$error"
            )
            assertEquals(
                RefreshFailureKind.NoConnection,
                RefreshFailureKind.of(error, ConnectivityState.NoConnection),
                "$error"
            )
        }
    }

    @Test
    fun `any error that is not the network is a load failure, even without a connection`() {
        listOf(
            DomainError.NotFound,
            DomainError.ServerError(500),
            DomainError.Forbidden,
            DomainError.Unauthorized,
            DomainError.StorageError
        ).forEach { error ->
            states.forEach { state ->
                assertEquals(RefreshFailureKind.LoadFailed, RefreshFailureKind.of(error, state), "$error $state")
            }
        }
    }
}
