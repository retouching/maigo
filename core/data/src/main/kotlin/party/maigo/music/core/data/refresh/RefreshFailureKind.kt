package party.maigo.music.core.data.refresh

import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.connectivity.ServerReachability
import party.maigo.music.core.model.DomainError

/** What a failed refresh tells a screen with nothing cached: its empty state. */
enum class RefreshFailureKind {
    /** « No connection »: no network, or the server did not answer while the connection is gone. */
    NoConnection,

    /** « Server unreachable »: a network is there and the server did not answer. */
    ServerUnreachable,

    /** « Loading failed »: the server answered with an error, or the device failed. */
    LoadFailed;

    companion object {
        /**
         * No connection wins: [DomainError.NetworkUnavailable] and any failure to get an answer while [state] is
         * [ConnectivityState.NoConnection] give [NoConnection], any other failure to get an answer gives
         * [ServerUnreachable], and only those errors may claim either.
         */
        fun of(error: DomainError, state: ConnectivityState): RefreshFailureKind = when {
            !ServerReachability.isNetworkFailure(error) -> LoadFailed
            error == DomainError.NetworkUnavailable || state == ConnectivityState.NoConnection -> NoConnection
            else -> ServerUnreachable
        }
    }
}
