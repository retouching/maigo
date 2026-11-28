package party.maigo.music.core.network.opensubsonic

import okhttp3.HttpUrl

/**
 * The https base URL to retry on, or null when the redirect is not an upgrade of the request to https on the
 * same host (case-insensitive, IDN-normalised by [HttpUrl]) and the same path. The port may differ, and a
 * single trailing slash difference is ignored. Userinfo, query and fragment of [location] are never used:
 * the target is rebuilt from [base].
 */
internal fun upgradeTarget(base: HttpUrl, requested: HttpUrl, location: String?): HttpUrl? {
    val destination = location?.let { requested.resolve(it) } ?: return null
    val sameOrigin = destination.scheme == "https" &&
        destination.host == requested.host &&
        destination.encodedPath.removeSuffix("/") == requested.encodedPath.removeSuffix("/")
    return if (sameOrigin) base.newBuilder().scheme("https").port(destination.port).build() else null
}
