package party.maigo.music.core.testing

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension

class TestDispatcherExtensionTest {
    @JvmField
    @RegisterExtension
    val extension = TestDispatcherExtension()

    @Test
    fun `provider returns the extension dispatcher for every slot`() {
        val provider = TestDispatcherProvider(extension.dispatcher)

        assertSame(extension.dispatcher, provider.io)
        assertSame(extension.dispatcher, provider.default)
        assertSame(extension.dispatcher, provider.main)
        assertSame(extension.dispatcher, provider.mainImmediate)
    }

    @Test
    fun `Dispatchers Main is driven by the extension scheduler`() {
        var ran = false

        CoroutineScope(Dispatchers.Main).launch { ran = true }
        assertFalse(ran)

        extension.scheduler.advanceUntilIdle()
        assertTrue(ran)
    }
}
