package party.maigo.music.core.testing

import kotlinx.coroutines.CoroutineDispatcher
import party.maigo.music.core.common.DispatcherProvider

/** [DispatcherProvider] returning the same [dispatcher] for every slot. */
class TestDispatcherProvider(dispatcher: CoroutineDispatcher) : DispatcherProvider {
    override val io: CoroutineDispatcher = dispatcher
    override val default: CoroutineDispatcher = dispatcher
    override val main: CoroutineDispatcher = dispatcher
    override val mainImmediate: CoroutineDispatcher = dispatcher
}
