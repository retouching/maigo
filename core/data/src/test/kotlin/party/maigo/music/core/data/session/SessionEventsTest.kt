package party.maigo.music.core.data.session

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.fakes.FakeSessionServerRepository
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.testing.RecordingLogger

@OptIn(ExperimentalCoroutinesApi::class)
class SessionEventsTest {
    private val servers = FakeSessionServerRepository()
    private val logger = RecordingLogger()
    private val session = SessionEvents(servers, logger)
    private val received = mutableListOf<SessionEvent>()
    private val rejected = SessionEvent.CredentialsRejected("https://music.example.org", "alice")

    private fun TestScope.collect() {
        backgroundScope.launch { session.events.collect { received += it } }
        runCurrent()
    }

    @Test
    fun `rejected credentials read the address and the username, sign out, then send one event`() = runTest {
        collect()

        assertEquals(AppResult.Success(Unit), session.credentialsRejected("srv"))
        runCurrent()

        assertEquals(listOf("credentials:srv", "signOut:srv"), servers.log.toList())
        assertEquals(listOf<SessionEvent>(rejected), received)
        assertTrue(session.isSignedOut("srv"))
    }

    @Test
    fun `two rejections at the same time sign out once and send one event`() = runTest {
        collect()
        servers.signOutGate = CompletableDeferred()
        val first = async { session.credentialsRejected("srv") }
        val second = async { session.credentialsRejected("srv") }
        runCurrent()
        assertEquals(listOf("srv"), servers.signOutCalls)

        servers.signOutGate?.complete(Unit)

        assertEquals(AppResult.Success(Unit), first.await())
        assertEquals(AppResult.Success(Unit), second.await())
        runCurrent()
        assertEquals(listOf("srv"), servers.signOutCalls)
        assertEquals(listOf<SessionEvent>(rejected), received)
    }

    @Test
    fun `a late rejection of a server already signed out does nothing`() = runTest {
        collect()
        session.credentialsRejected("srv")

        assertEquals(AppResult.Success(Unit), session.credentialsRejected("srv"))
        runCurrent()

        assertEquals(listOf("srv"), servers.signOutCalls)
        assertEquals(1, servers.credentialReads)
        assertEquals(listOf<SessionEvent>(rejected), received)
    }

    @Test
    fun `a failed sign-out sends nothing, returns its error, and the next rejection tries again`() = runTest {
        collect()
        servers.signOutResult = AppResult.Failure(DomainError.StorageError)

        assertEquals(AppResult.Failure(DomainError.StorageError), session.credentialsRejected("srv"))
        runCurrent()
        assertTrue(received.isEmpty())
        assertFalse(session.isSignedOut("srv"))

        servers.signOutResult = AppResult.Success(Unit)
        assertEquals(AppResult.Success(Unit), session.credentialsRejected("srv"))
        runCurrent()
        assertEquals(listOf("srv", "srv"), servers.signOutCalls)
        assertEquals(listOf<SessionEvent>(rejected), received)
    }

    @Test
    fun `unreadable credentials still sign out, with an empty address and username`() = runTest {
        collect()
        servers.credentialsResult = AppResult.Failure(DomainError.StorageError)

        session.credentialsRejected("srv")
        runCurrent()

        assertEquals(listOf("srv"), servers.signOutCalls)
        assertEquals(listOf<SessionEvent>(SessionEvent.CredentialsRejected("", "")), received)
    }

    @Test
    fun `a caller cancelled during the sign-out does not stop it nor its event`() = runTest {
        collect()
        servers.signOutGate = CompletableDeferred()
        val call = launch { session.credentialsRejected("srv") }
        runCurrent()

        call.cancel()
        servers.signOutGate?.complete(Unit)
        runCurrent()

        assertEquals(listOf<SessionEvent>(rejected), received)
        assertTrue(session.isSignedOut("srv"))
    }

    @Test
    fun `an event sent before anyone collects is delivered once`() = runTest {
        session.credentialsRejected("srv")

        assertEquals(rejected, session.events.first())
        collect()
        assertTrue(received.isEmpty())
    }

    @Test
    fun `an event taken by a collector cancelled before handling it goes to the next collector`() = runTest {
        val first = mutableListOf<SessionEvent>()
        val collector = launch { session.events.collect { first += it } }
        runCurrent()

        // The suspended collector is handed the event, then cancelled before it runs again.
        session.credentialsRejected("srv")
        collector.cancel()
        runCurrent()
        collect()

        assertTrue(first.isEmpty())
        assertEquals(listOf<SessionEvent>(rejected), received)
    }

    @Test
    fun `many events wait for a collector without any loss`() = runTest {
        (1..100).forEach { session.credentialsRejected("srv$it") }
        collect()

        assertEquals(100, received.size)
        assertTrue(logger.entries.isEmpty())
    }

    @Test
    fun `signing out sends SignedOut, and a later rejection of that server does nothing`() = runTest {
        collect()

        assertEquals(AppResult.Success(Unit), session.signOut("srv"))
        session.credentialsRejected("srv")
        runCurrent()

        assertEquals(listOf("signOut:srv"), servers.log.toList())
        assertEquals(listOf<SessionEvent>(SessionEvent.SignedOut), received)
    }

    @Test
    fun `a failed sign-out from the settings sends nothing`() = runTest {
        collect()
        servers.signOutResult = AppResult.Failure(DomainError.StorageError)

        assertEquals(AppResult.Failure(DomainError.StorageError), session.signOut("srv"))
        runCurrent()

        assertTrue(received.isEmpty())
        assertFalse(session.isSignedOut("srv"))
    }

    @Test
    fun `each server is signed out on its own`() = runTest {
        collect()
        session.credentialsRejected("a")
        session.credentialsRejected("b")
        runCurrent()

        assertEquals(listOf("a", "b"), servers.signOutCalls)
        assertEquals(2, received.size)
    }

    @Test
    fun `the rejection event hides the address and the username from its text`() {
        assertFalse(rejected.toString().contains("music.example.org"))
        assertFalse(rejected.toString().contains("alice"))
        val same = SessionEvent.CredentialsRejected("https://music.example.org", "alice")
        assertEquals(rejected, same)
        assertEquals(rejected.hashCode(), same.hashCode())
    }
}
