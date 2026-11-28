package party.maigo.music.core.testing

import java.io.IOException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class FakeSecretStoreTest {
    private val store = FakeSecretStore()

    @Test
    fun `read returns what was written`() = runTest {
        store.write("k", byteArrayOf(1, 2, 3))

        assertArrayEquals(byteArrayOf(1, 2, 3), store.read("k"))
    }

    @Test
    fun `read of an unknown key returns null`() = runTest {
        assertNull(store.read("missing"))
    }

    @Test
    fun `delete removes the entry`() = runTest {
        store.write("k", byteArrayOf(1))

        store.delete("k")

        assertNull(store.read("k"))
        assertEquals(emptySet<String>(), store.keys)
    }

    @Test
    fun `clear removes every entry`() = runTest {
        store.write("a", byteArrayOf(1))
        store.write("b", byteArrayOf(2))

        store.clear()

        assertEquals(emptySet<String>(), store.keys)
        assertNull(store.read("a"))
    }

    @Test
    fun `stored bytes are copied on write and on read`() = runTest {
        val input = byteArrayOf(1, 2)
        store.write("k", input)
        input[0] = 9
        store.read("k")?.set(1, 9)

        assertArrayEquals(byteArrayOf(1, 2), store.read("k"))
        assertArrayEquals(byteArrayOf(1, 2), store.snapshot()["k"])
    }

    @Test
    fun `forced write failure throws and keeps previous value`() = runTest {
        store.write("k", byteArrayOf(1))
        store.failWrites = true

        assertThrows(IOException::class.java) {
            runBlocking { store.write("k", byteArrayOf(2)) }
        }

        assertArrayEquals(byteArrayOf(1), store.read("k"))
    }
}
