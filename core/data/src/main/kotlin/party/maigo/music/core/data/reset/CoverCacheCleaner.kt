package party.maigo.music.core.data.reset

/** The cover image caches (disk and memory). Implemented in `:app`, on top of the image loader. */
interface CoverCacheCleaner {
    /** Empties the caches. Blocking: call it off the main thread. */
    fun clear()

    /** The bytes the disk cache holds. Blocking: call it off the main thread. */
    fun sizeBytes(): Long
}
