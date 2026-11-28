package party.maigo.music.core.data.reset

import party.maigo.music.core.common.AppResult

/**
 * Erases everything maigo stores on the device, so the next start behaves like a fresh install.
 * Every new persistent store (DataStore, media cache, downloads) must be erased here too, with a test.
 */
interface AppDataResetter {
    /**
     * Closes and deletes the database, then removes every secret (database key, server
     * credentials) and the Keystore key.
     * Collect `observeCurrentServer()` again afterwards: it opens a new, empty database.
     */
    suspend fun reset(): AppResult<Unit>
}
