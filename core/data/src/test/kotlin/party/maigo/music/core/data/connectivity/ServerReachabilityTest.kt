package party.maigo.music.core.data.connectivity

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.DomainError

class ServerReachabilityTest {
    private val reachability = ServerReachability()

    @Test
    fun `starts reachable`() {
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `an unreachable server is reported`() {
        reachability.reportFailure(DomainError.Unreachable)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a missing network is reported`() {
        reachability.reportFailure(DomainError.NetworkUnavailable)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a server that does not answer in time is reported`() {
        reachability.reportFailure(DomainError.Timeout)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `an error that is not about the network does not report anything`() {
        listOf(
            DomainError.Unauthorized,
            DomainError.Forbidden,
            DomainError.ServerError(500),
            DomainError.NotFound,
            DomainError.StorageError
        ).forEach {
            reachability.reportFailure(it)
            assertFalse(reachability.unreachable.value, "$it")
        }
    }

    @Test
    fun `an error that is not about the network keeps an unreachable server unreachable`() {
        reachability.reportFailure(DomainError.Unreachable)
        reachability.reportFailure(DomainError.Unauthorized)
        assertTrue(reachability.unreachable.value)
    }

    @Test
    fun `a success clears the state`() {
        reachability.reportFailure(DomainError.Unreachable)
        reachability.reportSuccess()
        assertFalse(reachability.unreachable.value)
    }

    @Test
    fun `clear forgets the state`() {
        reachability.reportFailure(DomainError.Unreachable)
        reachability.clear()
        assertFalse(reachability.unreachable.value)
    }
}
