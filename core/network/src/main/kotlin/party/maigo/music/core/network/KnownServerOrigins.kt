package party.maigo.music.core.network

import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject
import javax.inject.Singleton
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/**
 * Thread-safe set of the origins (scheme, host, port) of the registered servers, plus the origins being
 * validated. Filled by `:core:data`. [UserAgentInterceptor] sends the full User-Agent only to these origins.
 *
 * Lifecycle: the saved set is replaced as a whole by [setSaved] (and emptied on a reset or a read failure).
 * An origin under validation is known only while [whileValidating] runs, then forgotten, whatever the
 * outcome. Overlapping validations are counted per origin, so one finishing never ends the other.
 */
@Singleton
class KnownServerOrigins @Inject constructor() {
    private data class Origin(val scheme: String, val host: String, val port: Int)

    private val saved = AtomicReference<Set<Origin>>(emptySet())
    private val validating = AtomicReference<Map<Origin, Int>>(emptyMap())

    private val savedLock = Any()
    private val savedGeneration = AtomicLong(0)

    /** Generation of the saved set: [clearSaved] bumps it. Read it before computing a set for [setSaved]. */
    fun generation(): Long = savedGeneration.get()

    /**
     * Replaces the origins of the saved servers with those of [baseUrls]. With [expectedGeneration], the
     * call is discarded if [clearSaved] ran since that generation was read, so a computation that started
     * before a reset cannot bring an origin back.
     */
    fun setSaved(baseUrls: Collection<String>, expectedGeneration: Long? = null) {
        synchronized(savedLock) {
            if (expectedGeneration != null && expectedGeneration != savedGeneration.get()) return
            saved.set(baseUrls.mapNotNull { originOf(it) }.toSet())
        }
    }

    /** Forgets every saved origin and invalidates the computations in flight (used by a reset). */
    fun clearSaved() {
        synchronized(savedLock) {
            savedGeneration.incrementAndGet()
            saved.set(emptySet())
        }
    }

    /** Runs [block] with the origin of [baseUrl] known as a server under validation. */
    suspend fun <T> whileValidating(baseUrl: String, block: suspend () -> T): T {
        val origin = originOf(baseUrl) ?: return block()
        validating.updateAndGet { it + (origin to (it[origin] ?: 0) + 1) }
        try {
            return block()
        } finally {
            validating.updateAndGet { counts ->
                val left = (counts[origin] ?: 0) - 1
                if (left > 0) counts + (origin to left) else counts - origin
            }
        }
    }

    fun contains(url: HttpUrl): Boolean {
        val origin = originOf(url)
        return origin in saved.get() || origin in validating.get()
    }

    private fun originOf(baseUrl: String): Origin? = baseUrl.toHttpUrlOrNull()?.let { originOf(it) }

    private fun originOf(url: HttpUrl) = Origin(url.scheme, url.host, url.port)
}
