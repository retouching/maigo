package party.maigo.music.cover

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.serviceLoaderEnabled
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath
import party.maigo.music.core.data.reset.CoverCacheCleaner

/** The Coil image loader of the app: covers only, through the single OkHttp client. */
@Module
@InstallIn(SingletonComponent::class)
abstract class CoilModule {
    @Binds
    @Singleton
    abstract fun bindCoverCacheCleaner(cleaner: CoilCoverCacheCleaner): CoverCacheCleaner

    companion object {
        private const val DISK_CACHE_DIRECTORY = "covers"
        private const val DISK_CACHE_BYTES = 200L * 1024 * 1024

        @Provides
        @Singleton
        fun provideImageLoader(
            @ApplicationContext context: Context,
            client: OkHttpClient,
            coverFetcher: CoverFetcher.Factory
        ): ImageLoader = ImageLoader.Builder(context)
            // Coil would register a second network fetcher (own client, own User-Agent) through ServiceLoader.
            .serviceLoaderEnabled(false)
            .components {
                add(CoverKeyer())
                add(coverFetcher)
                add(OkHttpNetworkFetcherFactory(callFactory = { client }))
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve(DISK_CACHE_DIRECTORY).toOkioPath())
                    .maxSizeBytes(DISK_CACHE_BYTES)
                    .build()
            }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context).build() }
            .build()
    }
}
