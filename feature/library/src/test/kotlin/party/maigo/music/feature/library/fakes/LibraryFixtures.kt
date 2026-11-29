package party.maigo.music.feature.library.fakes

import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.AlbumItem
import party.maigo.music.core.model.library.ArtistItem
import party.maigo.music.core.model.library.LibraryTrackItem
import party.maigo.music.core.model.library.Pin
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.core.model.library.PlaylistItem

/** Invented library rows. */
object LibraryFixtures {
    fun albumItem(id: String, name: String = "Album $id", artist: String = "Mira Vale", year: Int? = 2024) =
        AlbumItem(id, name, artist, "ar-1", year, CoverArt("srv", "cv-$id"), favorite = false)

    fun artistItem(id: String, name: String = "Artist $id", albums: Int = 3) =
        ArtistItem(id, name, albums, null, favorite = false)

    fun playlistItem(id: String, name: String = "Playlist $id", owner: String? = "alice", songs: Int = 12) =
        PlaylistItem(id, name, owner, songs, null)

    fun trackItem(id: String, favorite: Boolean = false) =
        LibraryTrackItem(DetailFixtures.track(id, number = null, showArtists = true, favorite = favorite))

    fun pin(id: String, kind: PinKind = PinKind.Album, name: String = "Pinned $id", subtitle: String? = "Mira Vale") =
        Pin(kind, id, name, subtitle, CoverArt("srv", "cv-$id"))
}
