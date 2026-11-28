package party.maigo.music.core.data.reset

/** Empties the cover image caches (disk and memory). Implemented in `:app`, on top of the image loader. */
interface CoverCacheCleaner {
    /** Blocking: call it off the main thread. */
    fun clear()
}
