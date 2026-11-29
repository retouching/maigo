package party.maigo.music.navigation

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.fakes.FakeServerRepository

class SessionViewModelTest {
    @Test
    fun `hands over the events of the shared session`() = runTest {
        val servers = FakeServerRepository().apply { signOutResult = AppResult.Success(Unit) }
        val session = SessionEvents(servers, RecordingLogger())
        val viewModel = SessionViewModel(session)

        session.signOut("s1")

        assertEquals(SessionEvent.SignedOut, viewModel.events.first())
    }
}
