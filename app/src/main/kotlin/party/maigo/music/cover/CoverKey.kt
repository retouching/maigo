package party.maigo.music.cover

import coil3.request.Options
import coil3.size.Dimension
import party.maigo.music.core.model.home.CoverArt

/**
 * The key of a cover in the Coil caches (disk and memory): `<serverId>/<coverArtId>/<sizePx>`. It never holds
 * the Subsonic token, the salt or the user name, which only the request URL carries. Coil hashes it into the
 * disk file names, and the size makes every displayed size its own entry.
 */
internal object CoverKey {
    /** Requested when the request has no pixel size (an image of unknown display size). */
    const val DEFAULT_SIZE_PX = 512

    fun of(cover: CoverArt, sizePx: Int): String = "${cover.serverId}/${cover.coverArtId}/$sizePx"

    /**
     * The size the server must render, in pixels: the larger side of the size `MaigoCover` requested (the
     * displayed size), because the server returns a square. [DEFAULT_SIZE_PX] when the request has no pixel size.
     */
    fun sizePx(options: Options): Int {
        val width = (options.size.width as? Dimension.Pixels)?.px
        val height = (options.size.height as? Dimension.Pixels)?.px
        return listOfNotNull(width, height).maxOrNull() ?: DEFAULT_SIZE_PX
    }
}
