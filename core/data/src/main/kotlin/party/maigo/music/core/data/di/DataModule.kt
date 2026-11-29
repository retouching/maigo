package party.maigo.music.core.data.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import party.maigo.music.core.data.actions.DefaultItemActions
import party.maigo.music.core.data.actions.ItemActions
import party.maigo.music.core.data.detail.DefaultDetailRepository
import party.maigo.music.core.data.detail.DetailRepository
import party.maigo.music.core.data.favorites.DefaultFavoritesRepository
import party.maigo.music.core.data.favorites.FavoritesRepository
import party.maigo.music.core.data.home.DefaultHomeRepository
import party.maigo.music.core.data.home.HomeRepository
import party.maigo.music.core.data.library.DefaultLibraryRepository
import party.maigo.music.core.data.library.LibraryRepository
import party.maigo.music.core.data.pins.DefaultPinsRepository
import party.maigo.music.core.data.pins.PinsRepository
import party.maigo.music.core.data.reset.AppDataResetter
import party.maigo.music.core.data.reset.DefaultAppDataResetter
import party.maigo.music.core.data.search.DefaultSearchRepository
import party.maigo.music.core.data.search.SearchRepository
import party.maigo.music.core.data.server.DefaultServerRepository
import party.maigo.music.core.data.server.ServerRepository
import party.maigo.music.core.data.settings.DefaultSettingsRepository
import party.maigo.music.core.data.settings.SettingsRepository
import party.maigo.music.core.data.storage.DefaultStorageRepository
import party.maigo.music.core.data.storage.StorageRepository

@Suppress("TooManyFunctions") // one binding per repository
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
    abstract fun bindHomeRepository(repository: DefaultHomeRepository): HomeRepository

    @Binds
    @Singleton
    abstract fun bindFavoritesRepository(repository: DefaultFavoritesRepository): FavoritesRepository

    @Binds
    @Singleton
    abstract fun bindDetailRepository(repository: DefaultDetailRepository): DetailRepository

    @Binds
    @Singleton
    abstract fun bindPinsRepository(repository: DefaultPinsRepository): PinsRepository

    @Binds
    @Singleton
    abstract fun bindItemActions(actions: DefaultItemActions): ItemActions

    @Binds
    @Singleton
    abstract fun bindSearchRepository(repository: DefaultSearchRepository): SearchRepository

    @Binds
    @Singleton
    abstract fun bindLibraryRepository(repository: DefaultLibraryRepository): LibraryRepository

    @Binds
    @Singleton
    abstract fun bindStorageRepository(repository: DefaultStorageRepository): StorageRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(repository: DefaultSettingsRepository): SettingsRepository
}
