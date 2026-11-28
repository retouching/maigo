package party.maigo.music.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DefaultDispatcherProvider
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.common.SystemClock

/** App-wide bindings. `SecretRedactor` comes from `SecurityModule` in `:core:security`. */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()

    @Provides
    @Singleton
    fun provideClock(): Clock = SystemClock()
}
