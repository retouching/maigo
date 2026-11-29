package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.home.CoverArt

/** The items that can be pinned at the top of the library. */
enum class PinKind { Album, Artist, Playlist }

/** One pin of the library: a copy of the item taken when pinning. [subtitle] is the artist or the owner, if any. */
@Immutable
data class Pin(val kind: PinKind, val id: String, val name: String, val subtitle: String?, val cover: CoverArt?)
