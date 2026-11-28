package party.maigo.music.core.security

import android.util.AtomicFile
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.UTFDataFormatException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.GeneralSecurityException
import java.security.ProviderException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SecretStore

/**
 * [SecretStore] persisting every value encrypted by a [SecretCipher] in a single private file.
 *
 * File format (big-endian, `DataOutputStream`): `int version (1)`, `int count`, then per entry
 * `UTF key`, `int ivLength`, `iv`, `int dataLength`, `data`. Keys are stored in clear, values never are.
 * The file is rewritten atomically through [AtomicFile]; access is serialized by a [Mutex] and runs on
 * `dispatchers.io`. An unreadable file or entry yields `null` plus a warning that never contains the
 * value; the store keeps working and the next write replaces the damaged content.
 */
class FileSecretStore(
    private val file: File,
    private val cipher: SecretCipher,
    private val dispatchers: DispatcherProvider,
    private val logger: AppLogger
) : SecretStore {
    private val mutex = Mutex()

    override suspend fun read(key: String): ByteArray? = withContext(dispatchers.io) {
        mutex.withLock {
            val entry = load()[key] ?: return@withLock null
            try {
                cipher.decrypt(entry)
            } catch (e: GeneralSecurityException) {
                logger.warn(TAG, "Cannot decrypt a stored secret entry; ignoring it", e)
                null
            } catch (e: ProviderException) {
                logger.warn(TAG, "Keystore failure while decrypting a secret entry; ignoring it", e)
                null
            }
        }
    }

    override suspend fun write(key: String, value: ByteArray) {
        withContext(dispatchers.io) {
            mutex.withLock {
                val entries = load().toMutableMap()
                entries[key] = cipher.encrypt(value)
                save(entries)
            }
        }
    }

    override suspend fun delete(key: String) {
        withContext(dispatchers.io) {
            mutex.withLock {
                val entries = load().toMutableMap()
                if (entries.remove(key) != null) save(entries)
            }
        }
    }

    /**
     * Deletes the secrets file, its atomic-write leftovers and the quarantined copy, then destroys the cipher key,
     * so a broken Keystore key is replaced on the next write.
     * @throws IOException when a file is still there afterwards or the key cannot be destroyed.
     */
    override suspend fun clear() {
        withContext(dispatchers.io) {
            mutex.withLock {
                val corrupt = File(file.parentFile, file.name + CORRUPT_SUFFIX)
                AtomicFile(file).delete()
                corrupt.delete()
                cipher.destroyKey()
                if (file.exists() || corrupt.exists()) throw IOException("Cannot delete the secrets file")
            }
        }
    }

    private fun load(): Map<String, SecretCipher.Encrypted> {
        if (!file.exists()) return emptyMap()
        val bytes = AtomicFile(file).readFully()
        return try {
            decode(bytes)
        } catch (e: CorruptSecretsException) {
            quarantine(e)
        } catch (e: EOFException) {
            quarantine(e)
        } catch (e: UTFDataFormatException) {
            quarantine(e)
        }
    }

    /** Keeps the damaged file as `<name>.corrupt` (one copy) so the next write cannot destroy it. */
    private fun quarantine(cause: IOException): Map<String, SecretCipher.Encrypted> {
        logger.warn(TAG, "Secrets file is corrupt; moved to ${file.name}$CORRUPT_SUFFIX", cause)
        Files.move(
            file.toPath(),
            File(file.parentFile, file.name + CORRUPT_SUFFIX).toPath(),
            StandardCopyOption.REPLACE_EXISTING
        )
        return emptyMap()
    }

    private fun decode(bytes: ByteArray): Map<String, SecretCipher.Encrypted> {
        val input = DataInputStream(ByteArrayInputStream(bytes))
        if (input.readInt() != VERSION) throw CorruptSecretsException("Unsupported secrets file version")
        val count = input.readInt()
        if (count < 0 || count > bytes.size) throw CorruptSecretsException("Invalid entry count")
        val result = LinkedHashMap<String, SecretCipher.Encrypted>(count)
        repeat(count) {
            val key = input.readUTF()
            result[key] = SecretCipher.Encrypted(input.readBlock(bytes.size), input.readBlock(bytes.size))
        }
        return result
    }

    private fun DataInputStream.readBlock(max: Int): ByteArray {
        val length = readInt()
        if (length < 0 || length > max) throw CorruptSecretsException("Invalid block length")
        return ByteArray(length).also { readFully(it) }
    }

    private fun save(entries: Map<String, SecretCipher.Encrypted>) {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { out ->
            out.writeInt(VERSION)
            out.writeInt(entries.size)
            for ((key, encrypted) in entries) {
                out.writeUTF(key)
                out.writeInt(encrypted.iv.size)
                out.write(encrypted.iv)
                out.writeInt(encrypted.data.size)
                out.write(encrypted.data)
            }
        }
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(buffer.toByteArray())
            atomic.finishWrite(stream)
        } catch (@Suppress("TooGenericExceptionCaught") t: Throwable) {
            atomic.failWrite(stream)
            throw t
        }
    }

    private class CorruptSecretsException(message: String) : IOException(message)

    private companion object {
        const val CORRUPT_SUFFIX = ".corrupt"
        const val TAG = "FileSecretStore"
        const val VERSION = 1
    }
}
