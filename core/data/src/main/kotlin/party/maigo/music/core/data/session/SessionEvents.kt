package party.maigo.music.core.data.session

import java.util.Collections
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository

/**
 * The single place that forgets a server and tells the navigation. Every screen and worker that gets rejected
 * credentials calls [credentialsRejected]; the settings call [signOut]. One sign-out runs at a time: two screens
 * rejected together sign out once and send one event, and a rejection that arrives once the server is gone does
 * nothing. A sign-out is not cancellable, so the event is sent even when the caller left (the server row going away
 * ends the work of its screens).
 */
@Singleton
class SessionEvents @Inject constructor(private val servers: ServerRepository, private val logger: AppLogger) {
    /**
     * Unlimited: an event is sent once its server is already forgotten, so it must never be dropped (there is at most
     * one per server). An event taken by a collector cancelled before handling it (activity recreated, effect
     * restarted) is put back for the next collector.
     */
    private val channel: Channel<SessionEvent> = Channel(Channel.UNLIMITED) { undelivered -> send(undelivered) }
    private val lock = Mutex()

    /** Servers signed out during this run of the app. Ids are random and never reused, so nothing goes stale. */
    private val signedOut: MutableSet<String> = Collections.synchronizedSet(mutableSetOf())

    /** The events, each delivered once to a single collector, even if it was sent while nobody collected. */
    val events: Flow<SessionEvent> = channel.receiveAsFlow()

    /** True once [serverId] was signed out: its calls would only be rejected again. */
    fun isSignedOut(serverId: String): Boolean = serverId in signedOut

    /**
     * Forgets [serverId] after the server rejected its credentials, then sends [SessionEvent.CredentialsRejected]
     * with the address and the username, read first since signing out erases them. Success when the server is gone
     * (also when it already was); the sign-out failure otherwise, with no event, and the next rejection tries again.
     */
    suspend fun credentialsRejected(serverId: String): AppResult<Unit> = forget(serverId) {
        val credentials = (servers.credentials(serverId) as? AppResult.Success)?.value
        servers.signOut(serverId).also {
            if (it is AppResult.Success) {
                send(SessionEvent.CredentialsRejected(credentials?.baseUrl.orEmpty(), credentials?.username.orEmpty()))
            }
        }
    }

    /** Forgets [serverId] on request, then sends [SessionEvent.SignedOut]. No event when the sign-out failed. */
    suspend fun signOut(serverId: String): AppResult<Unit> = forget(serverId) {
        servers.signOut(serverId).also { if (it is AppResult.Success) send(SessionEvent.SignedOut) }
    }

    /** Never fails on an open unlimited channel; logged by type only if it ever does. */
    private fun send(event: SessionEvent) {
        val result = channel.trySend(event)
        if (result.isFailure) logger.error(TAG, "Session event not sent (${event::class.java.simpleName})")
    }

    private suspend fun forget(serverId: String, erase: suspend () -> AppResult<Unit>): AppResult<Unit> =
        lock.withLock {
            if (serverId in signedOut) return@withLock AppResult.Success(Unit)
            withContext(NonCancellable) {
                erase().also { if (it is AppResult.Success) signedOut += serverId }
            }
        }

    private companion object {
        const val TAG = "SessionEvents"
    }
}
