package party.maigo.music.core.network.opensubsonic

import java.io.IOException
import okhttp3.HttpUrl
import okhttp3.Request
import party.maigo.music.core.model.ServerCredentials

internal const val API_VERSION = "1.16.1"
internal const val CLIENT_NAME = "maigo"

/** An authenticated GET: a fresh salt and token per call, then the endpoint's own [params]. */
internal fun SubsonicAuth.signedRequest(
    base: HttpUrl,
    credentials: ServerCredentials,
    endpoint: String,
    params: List<Pair<String, String>> = emptyList()
): Request {
    val token = newToken(credentials.password)
    val url = base.newBuilder()
        .addPathSegments("rest/$endpoint.view")
        .addQueryParameter("u", credentials.username)
        .addQueryParameter("t", token.token)
        .addQueryParameter("s", token.salt)
        .addQueryParameter("v", API_VERSION)
        .addQueryParameter("c", CLIENT_NAME)
        .addQueryParameter("f", "json")
        .apply { params.forEach { (name, value) -> addQueryParameter(name, value) } }
        .build()
    return Request.Builder().url(url).get().build()
}

/** A failed call, with whether its TLS handshake had completed (the call had reached a network interceptor). */
internal class CallFailure(val original: IOException, val handshakeCompleted: Boolean) : IOException(original)
