package party.maigo.music.cover

import coil3.key.Keyer
import coil3.request.Options
import party.maigo.music.core.model.home.CoverArt

/** The memory cache key of a [CoverArt]: the same token-free key as the disk cache, see [CoverKey]. */
class CoverKeyer : Keyer<CoverArt> {
    override fun key(data: CoverArt, options: Options): String = CoverKey.of(data, CoverKey.sizePx(options))
}
