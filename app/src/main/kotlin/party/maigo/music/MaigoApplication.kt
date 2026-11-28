package party.maigo.music

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import dagger.Lazy
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class MaigoApplication :
    Application(),
    SingletonImageLoader.Factory {
    @Inject
    lateinit var imageLoader: Lazy<ImageLoader>

    /** Coil's singleton is the Hilt one, so `AsyncImage` loads covers through the single OkHttp client. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader.get()
}
