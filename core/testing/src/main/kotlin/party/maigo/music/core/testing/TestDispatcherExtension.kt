package party.maigo.music.core.testing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.extension.AfterEachCallback
import org.junit.jupiter.api.extension.BeforeEachCallback
import org.junit.jupiter.api.extension.ExtensionContext

/**
 * Replaces `Dispatchers.Main` with a [StandardTestDispatcher] around each test.
 *
 * A standard (queued) dispatcher is used so tests control execution explicitly through [scheduler]
 * (`advanceUntilIdle`, `runCurrent`), which exposes ordering bugs that an unconfined dispatcher would hide.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TestDispatcherExtension :
    BeforeEachCallback,
    AfterEachCallback {
    val scheduler: TestCoroutineScheduler = TestCoroutineScheduler()
    val dispatcher: TestDispatcher = StandardTestDispatcher(scheduler)

    override fun beforeEach(context: ExtensionContext) {
        Dispatchers.setMain(dispatcher)
    }

    override fun afterEach(context: ExtensionContext) {
        Dispatchers.resetMain()
    }
}
