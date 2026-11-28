package party.maigo.music.core.network

import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.SecretRedactor

/**
 * Logs method, path and status code only. The host is replaced by `[server]` and the query goes through
 * [SecretRedactor]; the username (`u`) is masked too.
 */
class RedactingLoggingInterceptor(private val logger: AppLogger, private val redactor: SecretRedactor) :
    Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val target = describe(request.method, request.url.encodedPath, request.url.encodedQuery)
        try {
            val response = chain.proceed(request)
            logger.debug(TAG, "$target -> ${response.code}")
            return response
        } catch (e: IOException) {
            logger.debug(TAG, "$target failed: ${e.javaClass.simpleName}")
            throw e
        }
    }

    private fun describe(method: String, path: String, query: String?): String {
        val safeQuery = query?.let { redactor.redact("?$it").replace(USER_REGEX, "$1[REDACTED]") }.orEmpty()
        return "$method [server]$path$safeQuery"
    }

    private companion object {
        const val TAG = "Network"
        val USER_REGEX = Regex("""([?&](?:u|username)=)[^&\s]+""", RegexOption.IGNORE_CASE)
    }
}
