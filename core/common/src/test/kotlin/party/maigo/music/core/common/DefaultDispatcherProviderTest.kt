package party.maigo.music.core.common

import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test

class DefaultDispatcherProviderTest {
    @Test
    fun `background dispatchers map to the coroutine defaults without touching Main`() {
        val provider = DefaultDispatcherProvider()

        assertSame(Dispatchers.IO, provider.io)
        assertSame(Dispatchers.Default, provider.default)
    }
}
