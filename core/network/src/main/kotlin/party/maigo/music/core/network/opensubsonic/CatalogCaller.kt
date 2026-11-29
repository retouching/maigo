package party.maigo.music.core.network.opensubsonic

import java.io.IOException
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.opensubsonic.dto.CatalogResponseDto

private const val CODE_GENERIC = 0
private const val CODE_NOT_AUTHORIZED = 50
private const val CODE_NOT_FOUND = 70

/** The answer is `ok` but lacks the payload the call needs. */
internal class UnsupportedPayload : RuntimeException()

/**
 * Catalog call to the saved base URL only: authenticated GET, JSON body decoded as a stream, a redirect is an
 * error and never followed. Shared by the catalog reads and the library browsing and favorites calls.
 */
internal class CatalogCaller(
    client: OkHttpClient,
    json: Json,
    private val auth: SubsonicAuth,
    private val dispatchers: DispatcherProvider
) {
    private val calls = StreamedCalls(client, json)

    /**
     * When the server has no such endpoint (Subsonic code 0 or 70) and [onMissingEndpoint] is given, that value
     * is the success result.
     */
    suspend fun <T> call(
        credentials: ServerCredentials,
        endpoint: String,
        params: List<Pair<String, String>> = emptyList(),
        onMissingEndpoint: (() -> T)? = null,
        extract: (CatalogResponseDto) -> T
    ): AppResult<T> = withContext(dispatchers.io) {
        val base = credentials.baseUrl.toHttpUrlOrNull()
            ?: return@withContext AppResult.Failure(DomainError.InvalidUrl)
        try {
            val outcome = calls.execute(auth.signedRequest(base, credentials, endpoint, params))
            when (outcome) {
                is StreamedReply.Failed -> AppResult.Failure(outcome.error)
                is StreamedReply.Decoded -> {
                    val response = outcome.response
                    if (response.status == "ok") {
                        AppResult.Success(extract(response))
                    } else {
                        val code = response.error?.code
                        if (onMissingEndpoint != null && (code == CODE_GENERIC || code == CODE_NOT_FOUND)) {
                            AppResult.Success(onMissingEndpoint())
                        } else {
                            AppResult.Failure(mapCatalogError(code))
                        }
                    }
                }
            }
        } catch (e: IOException) {
            val failure = e as? CallFailure
            AppResult.Failure(mapIoError(failure?.original ?: e, failure?.handshakeCompleted ?: false))
        } catch (_: UnsupportedPayload) {
            AppResult.Failure(DomainError.UnsupportedServer)
        }
    }
}

private fun mapCatalogError(code: Int?): DomainError = when (code) {
    CODE_NOT_AUTHORIZED -> DomainError.Forbidden
    CODE_NOT_FOUND -> DomainError.NotFound
    else -> mapApiError(code)
}
