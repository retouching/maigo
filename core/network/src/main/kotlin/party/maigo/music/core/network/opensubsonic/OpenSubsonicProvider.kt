package party.maigo.music.core.network.opensubsonic

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.inject.Inject
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerInfo
import party.maigo.music.core.network.MusicProvider
import party.maigo.music.core.network.opensubsonic.dto.SubsonicEnvelopeDto
import party.maigo.music.core.network.opensubsonic.dto.SubsonicResponseDto

class OpenSubsonicProvider @Inject constructor(
    private val client: OkHttpClient,
    private val json: Json,
    private val auth: SubsonicAuth,
    private val dispatchers: DispatcherProvider
) : MusicProvider {
    override suspend fun ping(credentials: ServerCredentials): AppResult<ServerInfo> = withContext(dispatchers.io) {
        val base = credentials.baseUrl.toHttpUrlOrNull()
            ?: return@withContext AppResult.Failure(DomainError.InvalidUrl)
        val token = auth.newToken(credentials.password)
        val url = base.newBuilder()
            .addPathSegments("rest/ping.view")
            .addQueryParameter("u", credentials.username)
            .addQueryParameter("t", token.token)
            .addQueryParameter("s", token.salt)
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", CLIENT_NAME)
            .addQueryParameter("f", "json")
            .build()
        try {
            val reply = execute(Request.Builder().url(url).get().build())
            if (reply.code in HTTP_SUCCESS) parse(reply.body) else AppResult.Failure(DomainError.UnsupportedServer)
        } catch (e: IOException) {
            AppResult.Failure(mapIoError(e))
        }
    }

    private class Reply(val code: Int, val body: String)

    /** Runs the call asynchronously so that cancelling the coroutine cancels the HTTP call. */
    private suspend fun execute(request: Request): Reply = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    continuation.resumeWithException(e)
                }

                override fun onResponse(call: Call, response: Response) {
                    try {
                        response.use { continuation.resume(Reply(it.code, it.peekBody(MAX_BODY_BYTES).string())) }
                    } catch (e: IOException) {
                        continuation.resumeWithException(e)
                    }
                }
            }
        )
    }

    private fun parse(body: String): AppResult<ServerInfo> {
        val response = decode(body) ?: return AppResult.Failure(DomainError.UnsupportedServer)
        return when (response.status) {
            "ok" -> AppResult.Success(response.toServerInfo())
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

    private fun SubsonicResponseDto.toServerInfo() = ServerInfo(
        serverType = type,
        serverVersion = serverVersion,
        apiVersion = version ?: API_VERSION,
        openSubsonic = openSubsonic
    )

    private fun mapApiError(code: Int?): DomainError = when (code) {
        CODE_WRONG_CREDENTIALS, CODE_TOKEN_UNSUPPORTED -> DomainError.Unauthorized
        CODE_CLIENT_TOO_OLD -> DomainError.UnsupportedServer
        CODE_SERVER_TOO_OLD -> DomainError.ServerTooOld
        else -> DomainError.ServerError(code)
    }

    private fun mapIoError(e: IOException): DomainError {
        // With several routes (IPv6 then IPv4), OkHttp reports the first failure and suppresses the others.
        val cause = related(e).firstOrNull { it is SSLException } ?: e
        return when (cause) {
            is SocketTimeoutException -> DomainError.Timeout
            is UnknownHostException, is NoRouteToHostException, is ConnectException -> DomainError.Unreachable
            is SSLPeerUnverifiedException -> DomainError.UntrustedCertificate
            is SSLHandshakeException -> if (hasCertificateCause(cause)) {
                DomainError.UntrustedCertificate
            } else {
                DomainError.UnsupportedServer
            }
            else -> DomainError.Unreachable
        }
    }

    /** The throwable, its causes and their suppressed exceptions. */
    private fun related(root: Throwable, depth: Int = 0): List<Throwable> {
        if (depth > MAX_CAUSE_DEPTH) return emptyList()
        val children = listOfNotNull(root.cause) + root.suppressed
        return listOf(root) + children.flatMap { related(it, depth + 1) }
    }

    private fun hasCertificateCause(e: Throwable): Boolean = generateSequence(e) { it.cause }
        .any { it is CertPathValidatorException || it is CertificateException }

    private companion object {
        const val MAX_CAUSE_DEPTH = 5
        const val MAX_BODY_BYTES = 1L shl 20
        val HTTP_SUCCESS = 200..299
        const val API_VERSION = "1.16.1"
        const val CLIENT_NAME = "maigo"
        const val CODE_CLIENT_TOO_OLD = 20
        const val CODE_SERVER_TOO_OLD = 30
        const val CODE_WRONG_CREDENTIALS = 40
        const val CODE_TOKEN_UNSUPPORTED = 41
    }
}
