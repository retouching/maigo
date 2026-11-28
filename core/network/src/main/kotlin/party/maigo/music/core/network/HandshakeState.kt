package party.maigo.music.core.network

import okhttp3.Interceptor
import okhttp3.Response

/** Set once a call reaches the network interceptors, that is, once its connection and TLS handshake are done. */
internal class HandshakeState {
    @Volatile
    var completed: Boolean = false
}

/** Marks the [HandshakeState] tagged on the request. Must be the first network interceptor. */
internal class HandshakeMarkerInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        chain.request().tag(HandshakeState::class.java)?.completed = true
        return chain.proceed(chain.request())
    }
}
