package party.maigo.music.core.network.opensubsonic

import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.CatalogReader
import party.maigo.music.core.network.FavoritesWriter
import party.maigo.music.core.network.HandshakeState
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.LibraryBrowser
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.PingResult
import party.maigo.music.core.network.opensubsonic.dto.SubsonicEnvelopeDto
import party.maigo.music.core.network.opensubsonic.dto.SubsonicResponseDto

private const val CODE_CLIENT_TOO_OLD = 20
private const val CODE_SERVER_TOO_OLD = 30
private const val CODE_WRONG_CREDENTIALS = 40

class OpenSubsonicProvider private constructor(
    private val client: OkHttpClient,
    private val json: Json,
    private val auth: SubsonicAuth,
    private val dispatchers: DispatcherProvider,
    private val origins: KnownServerOrigins,
    private val library: OpenSubsonicLibrary
) : MusicProvider,
    CatalogReader by OpenSubsonicCatalog(client, json, auth, dispatchers),
    LibraryBrowser by library,
    FavoritesWriter by library {
    @Inject
    constructor(
        client: OkHttpClient,
        json: Json,
        auth: SubsonicAuth,
        dispatchers: DispatcherProvider,
        origins: KnownServerOrigins
    ) : this(client, json, auth, dispatchers, origins, OpenSubsonicLibrary(client, json, auth, dispatchers))

    override suspend fun ping(credentials: ServerCredentials): AppResult<PingResult> = withContext(dispatchers.io) {
        val base = credentials.baseUrl.toHttpUrlOrNull()
            ?: return@withContext AppResult.Failure(DomainError.InvalidUrl)
        try {
            val request = pingRequest(base, credentials)
            val reply = execute(request)
            if (!reply.isRedirect) return@withContext parse(reply, credentials.baseUrl)
            // At most one hop, and only an upgrade to https on the same host and path. The request is rebuilt
            // on the new origin with a fresh token: the query of the Location header is never reused.
            val target = upgradeTarget(base, request.url, reply.location)
                ?: return@withContext AppResult.Failure(DomainError.RedirectNotFollowed)
            val upgraded = origins.whileValidating(target.toString()) {
                execute(pingRequest(target, credentials))
            }
            if (upgraded.isRedirect) {
                AppResult.Failure(DomainError.RedirectNotFollowed)
            } else {
                parse(upgraded, target.toString().trimEnd('/'))
            }
        } catch (e: IOException) {
            val failure = e as? CallFailure
            AppResult.Failure(mapIoError(failure?.original ?: e, failure?.handshakeCompleted ?: false))
        }
    }

    override fun coverArtUrl(credentials: ServerCredentials, coverArtId: String, sizePx: Int): String? {
        val base = credentials.baseUrl.toHttpUrlOrNull() ?: return null
        return auth.signedRequest(
            base,
            credentials,
            "getCoverArt",
            listOf("id" to coverArtId, "size" to sizePx.toString())
        ).url.toString()
    }

    private fun pingRequest(base: HttpUrl, credentials: ServerCredentials): Request =
        auth.signedRequest(base, credentials, "ping")

    private class Reply(val code: Int, val body: String, val location: String?) {
        val isRedirect get() = code in HTTP_REDIRECT
    }

    /** Runs the call asynchronously so that cancelling the coroutine cancels the HTTP call. */
    private suspend fun execute(request: Request): Reply = suspendCancellableCoroutine { continuation ->
        val handshake = HandshakeState()
        val call = client.newCall(request.newBuilder().tag(HandshakeState::class.java, handshake).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(CallFailure(e, handshake.completed))
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use {
                            continuation.resume(
                                Reply(it.code, it.peekBody(MAX_BODY_BYTES).string(), it.header("Location"))
                            )
                        }
                    } catch (e: IOException) {
                        continuation.resumeWithException(CallFailure(e, handshake.completed))
                    }
                }
            }
        )
    }

    private fun parse(reply: Reply, baseUrl: String): AppResult<PingResult> {
        val response = if (reply.code in HTTP_SUCCESS) decode(reply.body) else null
        return when (response?.status) {
            "ok" -> AppResult.Success(PingResult(response.toServerInfo(), baseUrl))
            "failed" -> AppResult.Failure(mapApiError(response.error?.code))
            else -> AppResult.Failure(DomainError.UnsupportedServer)
        }
    }

    private fun decode(body: String): SubsonicResponseDto? = try {
        json.decodeFromString<SubsonicEnvelopeDto>(body).response
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private companion object {
        const val MAX_BODY_BYTES = 1L shl 20
        const val MAX_CATALOG_BYTES = 8L shl 20
        val HTTP_SUCCESS = 200..299
        val HTTP_REDIRECT = 300..399
    }
}

private fun SubsonicResponseDto.toServerInfo() = ServerInfo(
    serverType = type,
    serverVersion = serverVersion,
    apiVersion = version ?: API_VERSION,
    openSubsonic = openSubsonic
)

internal fun mapApiError(code: Int?): DomainError = when (code) {
    CODE_WRONG_CREDENTIALS -> DomainError.Unauthorized
    CODE_CLIENT_TOO_OLD -> DomainError.UnsupportedServer
    CODE_SERVER_TOO_OLD -> DomainError.ServerTooOld
    else -> DomainError.ServerError(code)
}
