package party.maigo.music.core.data.server

import java.net.IDN
import java.net.URI
import java.net.URISyntaxException
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.DomainError

/**
 * Turns what the user typed into a canonical server base URL: lowercase scheme and ASCII host,
 * port kept, trailing slash, query and fragment dropped.
 */
object UrlNormalizer {
    private val schemePattern = Regex("^([a-zA-Z][a-zA-Z0-9+.-]*)://(.*)$")
    private val hostPattern = Regex("^[a-z0-9_][a-z0-9_.-]*$")
    private val pathPattern = Regex("^[A-Za-z0-9\\-._~!$&'()*+,;=:@%/]*$")
    private val allowedSchemes = setOf("http", "https")
    private const val DEFAULT_SCHEME = "https"
    private const val MAX_PORT = 65_535

    fun normalize(raw: String): AppResult<String> {
        val trimmed = raw.trim()
        val match = schemePattern.matchEntire(trimmed)
        val scheme = match?.groupValues?.get(1)?.lowercase() ?: DEFAULT_SCHEME
        val remainder = match?.groupValues?.get(2) ?: trimmed
        val withoutExtras = remainder.substringBefore('#').substringBefore('?')
        val authority = withoutExtras.substringBefore('/')
        val path = withoutExtras.removePrefix(authority).trimEnd('/')
        // A leftover ":/" means a malformed or doubled scheme such as "http:/x.fr" or "https://http://x".
        val hostAndPort = if (scheme in allowedSchemes && ":/" !in withoutExtras && '@' !in authority) {
            splitAuthority(authority)
        } else {
            null
        }
        return if (hostAndPort != null && pathPattern.matches(path)) {
            AppResult.Success("$scheme://$hostAndPort$path")
        } else {
            AppResult.Failure(DomainError.InvalidUrl)
        }
    }

    /** Returns `host` or `host:port` with an ASCII lowercase host, or null when invalid. */
    private fun splitAuthority(authority: String): String? {
        val bracketed = authority.startsWith("[")
        val end = authority.indexOf(']')
        val colon = if (bracketed) authority.indexOf(':', end + 1) else authority.lastIndexOf(':')
        val host = if (colon >= 0) authority.substring(0, colon) else authority
        val port = if (colon >= 0) authority.substring(colon + 1) else null
        val asciiHost = if (bracketed) bracketedHost(host) else asciiHost(host)
        val portOk = port == null ||
            (
                port.isNotEmpty() &&
                    port.all { it in '0'..'9' } &&
                    port.length <= 5 &&
                    port.toInt() in 1..MAX_PORT
                )
        return if (asciiHost != null && portOk) asciiHost + (port?.let { ":${it.toInt()}" } ?: "") else null
    }

    private fun asciiHost(host: String): String? {
        val ascii = try {
            IDN.toASCII(host).lowercase().removeSuffix(".")
        } catch (_: IllegalArgumentException) {
            null
        }
        return ascii?.takeIf { hostPattern.matches(it) && !it.endsWith(".") }
    }

    private fun bracketedHost(host: String): String? = try {
        host.takeIf { it.endsWith("]") && URI("http://$it").host != null }?.lowercase()
    } catch (_: URISyntaxException) {
        null
    }
}
