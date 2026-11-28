package party.maigo.music.core.data.cover

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.network.MusicProvider

/**
 * Builds the signed `getCoverArt` URL of a cover when an image is requested. The URL holds the Subsonic token, so
 * it is never stored, logged or used as a cache key. The credentials of each server are read once and kept in
 * memory (reading them decrypts a secret), until [clear] runs on a reset. Parallel requests share one read.
 */
@Singleton
class CoverArtUrls @Inject constructor(private val servers: ServerRepository, private val provider: MusicProvider) {
    /** Serializes the reads: a screen asks for many covers at once, and each read decrypts a secret. */
    private val readLock = Mutex()

    private val credentials = ConcurrentHashMap<String, ServerCredentials>()

    /** Bumped by [clear]: a read that started before a clear must not put its credentials back. */
    private val generation = AtomicInteger()

    /** The URL of [cover] at [sizePx], or null when the credentials cannot be read or the address is invalid. */
    suspend fun url(cover: CoverArt, sizePx: Int): String? {
        val known = credentials(cover.serverId) ?: return null
        return provider.coverArtUrl(known, cover.coverArtId, sizePx)
    }

    /** Forgets every cached credential. */
    fun clear() {
        generation.incrementAndGet()
        credentials.clear()
    }

    private suspend fun credentials(serverId: String): ServerCredentials? = credentials[serverId] ?: readLock.withLock {
        // Single flight: parallel requests wait here, then find the credentials the first one cached.
        credentials[serverId] ?: read(serverId)
    }

    private suspend fun read(serverId: String): ServerCredentials? {
        val startedAt = generation.get()
        val read = (servers.credentials(serverId) as? AppResult.Success)?.value
        // A clear between the read and the put leaves the cache empty; the next call reads again.
        if (read != null && generation.get() == startedAt) {
            credentials[serverId] = read
            if (generation.get() != startedAt) credentials.remove(serverId)
        }
        return read
    }
}
