package party.maigo.music.navigation

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.data.session.SessionEvents

/** Hands the shared session events to the root navigation, the only collector. */
@HiltViewModel
class SessionViewModel @Inject constructor(session: SessionEvents) : ViewModel() {
    val events: Flow<SessionEvent> = session.events
}
