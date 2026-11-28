package party.maigo.music.core.testing

import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import party.maigo.music.core.common.SecretStore

/** In-memory [SecretStore] that copies byte arrays and can simulate write failures. */
class FakeSecretStore : SecretStore {
    private val entries = ConcurrentHashMap<String, ByteArray>()

    /** When true, [write] throws an [IOException] and leaves the store untouched. */
    @Volatile
    var failWrites: Boolean = false

    val keys: Set<String> get() = entries.keys.toSet()

    /** Copy of everything currently held, for assertions. */
    fun snapshot(): Map<String, ByteArray> = entries.mapValues { it.value.copyOf() }

    override suspend fun read(key: String): ByteArray? = entries[key]?.copyOf()

    override suspend fun write(key: String, value: ByteArray) {
        if (failWrites) throw IOException("Forced write failure for key '$key'")
        entries[key] = value.copyOf()
    }

    override suspend fun delete(key: String) {
        entries.remove(key)
    }

    override suspend fun clear() {
        entries.clear()
    }
}
