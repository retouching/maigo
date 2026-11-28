package party.maigo.music.core.data.di

import android.content.Context
import android.net.ConnectivityManager
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import party.maigo.music.core.data.connectivity.AndroidConnectivityMonitor
import party.maigo.music.core.data.connectivity.ConnectivityMonitor

/** Network state bindings, in their own module so instrumented tests can replace the monitor alone. */
@Module
@InstallIn(SingletonComponent::class)
abstract class ConnectivityModule {
    @Binds
    @Singleton
    abstract fun bindConnectivityMonitor(monitor: AndroidConnectivityMonitor): ConnectivityMonitor

    companion object {
        @Provides
        fun provideConnectivityManager(@ApplicationContext context: Context): ConnectivityManager? =
            context.getSystemService(ConnectivityManager::class.java)
    }
}
