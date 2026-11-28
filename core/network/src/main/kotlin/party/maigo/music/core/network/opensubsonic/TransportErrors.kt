package party.maigo.music.core.network.opensubsonic

import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.cert.CertPathValidatorException
import java.security.cert.CertificateException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import party.maigo.music.core.model.DomainError

private const val MAX_CAUSE_DEPTH = 5

/**
 * Maps a transport failure to a domain error. A TLS failure means "not a TLS server" only while the
 * handshake had not completed ([handshakeCompleted] false): a handshake failure, or an `SSLException`
 * raised before the handshake ends, such as a plain HTTP reply to the TLS hello. Any other TLS error after
 * the handshake is a lost connection ([DomainError.Unreachable]).
 */
internal fun mapIoError(e: IOException, handshakeCompleted: Boolean): DomainError {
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
        is SSLException -> if (handshakeCompleted) DomainError.Unreachable else DomainError.UnsupportedServer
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
