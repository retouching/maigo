package party.maigo.music.core.network

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.SecretRedactor

/**
 * Logs method, path and status code only. The host is replaced by `[server]` and the query string is never
 * logged: it holds the credentials but also what the user searched, a genre or item ids. The path still goes
 * through [SecretRedactor] as a safety net.
 */
class RedactingLoggingInterceptor(private val logger: AppLogger, private val redactor: SecretRedactor) :
    Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val target = "${request.method} [server]${redactor.redact(request.url.encodedPath)}"
        try {
            val response = chain.proceed(request)
            logger.debug(TAG, "$target -> ${response.code}")
            return response
        } catch (e: IOException) {
            logger.debug(TAG, "$target failed: ${e.javaClass.simpleName}")
            throw e
        }
    }

    private companion object {
        const val TAG = "Network"
    }
}
