package party.maigo.music.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.di.ConnectivityModule

/**
 * A connectivity monitor the test drives: online by default, so the journeys do not depend on the emulator network
 * state. [setOnline] moves the banner flag, [isOnline] and the generation together, like a real network change.
 */
class ControllableConnectivityMonitor : ConnectivityMonitor {
    private val state = MutableStateFlow(true)
    private val generation = AtomicLong()

    override val online: StateFlow<Boolean> = state.asStateFlow()

    override fun isOnline(): Boolean = state.value

    override fun generation(): Long = generation.get()

    fun setOnline(value: Boolean) {
        if (state.value == value) return
        generation.incrementAndGet()
        state.value = value
    }
}

/** Replaces the system monitor with a [ControllableConnectivityMonitor], injectable in a test to drive it. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ConnectivityModule::class])
object TestConnectivityModule {
    @Provides
    @Singleton
    fun provideControllableMonitor(): ControllableConnectivityMonitor = ControllableConnectivityMonitor()

    @Provides
    @Singleton
    fun provideConnectivityMonitor(monitor: ControllableConnectivityMonitor): ConnectivityMonitor = monitor
}
