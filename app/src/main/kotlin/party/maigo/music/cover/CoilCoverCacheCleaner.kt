package party.maigo.music.cover

import coil3.ImageLoader
import javax.inject.Inject
import party.maigo.music.core.data.reset.CoverCacheCleaner

/**
 * Empties the Coil memory and disk caches, so no cover of a reset install stays on the device. A load already in
 * flight when [clear] runs can still write its cover afterwards: the window is narrow (the app leaves the
 * screens that load covers right after a reset), and the next reset or the 200 MB LRU limit removes the leftover.
 */
class CoilCoverCacheCleaner @Inject constructor(private val imageLoader: ImageLoader) : CoverCacheCleaner {
    override fun clear() {
        imageLoader.memoryCache?.clear()
        imageLoader.diskCache?.clear()
    }

    override fun sizeBytes(): Long = imageLoader.diskCache?.size ?: 0L
}
