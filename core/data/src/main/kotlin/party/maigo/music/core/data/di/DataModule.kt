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
import party.maigo.music.core.data.home.DefaultHomeRepository
import party.maigo.music.core.data.home.HomeRepository
import party.maigo.music.core.data.reset.AppDataResetter
import party.maigo.music.core.data.reset.DefaultAppDataResetter
import party.maigo.music.core.data.server.DefaultServerRepository
import party.maigo.music.core.data.server.ServerRepository

@Module
@InstallIn(SingletonComponent::class)
abstract class DataModule {
    @Binds
    @Singleton
    abstract fun bindServerRepository(repository: DefaultServerRepository): ServerRepository

    @Binds
    @Singleton
    abstract fun bindAppDataResetter(resetter: DefaultAppDataResetter): AppDataResetter

    @Binds
    @Singleton
    abstract fun bindConnectivityMonitor(monitor: AndroidConnectivityMonitor): ConnectivityMonitor

    @Binds
    @Singleton
    abstract fun bindHomeRepository(repository: DefaultHomeRepository): HomeRepository

    companion object {
        @Provides
        fun provideConnectivityManager(@ApplicationContext context: Context): ConnectivityManager? =
            context.getSystemService(ConnectivityManager::class.java)
    }
}
