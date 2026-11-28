package party.maigo.music.cover

import coil3.ImageLoader
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.request.Options
import coil3.toUri
import javax.inject.Inject
import party.maigo.music.core.data.cover.CoverArtUrls
import party.maigo.music.core.model.home.CoverArt

/**
 * Loads a [CoverArt]: asks [CoverArtUrls] for the signed `getCoverArt` URL at the size of the request, then hands
 * that URL to Coil's network fetcher (the single OkHttp client). The disk cache key is replaced by [CoverKey], so
 * the token and the salt, which change on every call, never reach the cache. Without a URL (credentials
 * unreadable, invalid address) there is no result and the load fails.
 */
class CoverFetcher private constructor(
    private val cover: CoverArt,
    private val options: Options,
    private val imageLoader: ImageLoader,
    private val urls: CoverArtUrls
) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val sizePx = CoverKey.sizePx(options)
        val url = urls.url(cover, sizePx) ?: return null
        val keyed = options.copy(diskCacheKey = CoverKey.of(cover, sizePx))
        return imageLoader.components.newFetcher(url.toUri(), keyed, imageLoader)?.first?.fetch()
    }

    class Factory @Inject constructor(private val urls: CoverArtUrls) : Fetcher.Factory<CoverArt> {
        override fun create(data: CoverArt, options: Options, imageLoader: ImageLoader): Fetcher =
            CoverFetcher(data, options, imageLoader, urls)
    }
}
