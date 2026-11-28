package party.maigo.music.core.network

import okhttp3.Interceptor
import okhttp3.OkHttp
import okhttp3.Response

/**
 * Sets the `User-Agent` of every network hop, replacing the one OkHttp, Coil or Media3 set. Install it
 * with `addNetworkInterceptor` so a redirect to another origin gets the form for that origin.
 */
class UserAgentInterceptor(private val userAgent: UserAgent, private val knownOrigins: KnownServerOrigins) :
    Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val value = if (knownOrigins.contains(request.url)) {
            userAgent.full("okhttp", OkHttp.VERSION)
        } else {
            userAgent.short()
        }
        return chain.proceed(request.newBuilder().header(USER_AGENT_HEADER, value).build())
    }

    private companion object {
        const val USER_AGENT_HEADER = "User-Agent"
    }
}
