package party.maigo.music.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import party.maigo.music.core.data.connectivity.ConnectivityMonitor
import party.maigo.music.core.data.di.ConnectivityModule

/** Always online, so the banner stays hidden and the journeys do not depend on the emulator network state. */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ConnectivityModule::class])
object TestConnectivityModule {
    @Provides
    @Singleton
    fun provideConnectivityMonitor(): ConnectivityMonitor = object : ConnectivityMonitor {
        override val online: StateFlow<Boolean> = MutableStateFlow(true)

        override fun isOnline(): Boolean = true
    }
}
