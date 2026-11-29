package party.maigo.music.feature.favorites.fakes

import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteArtistRef
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack

/** Invented favorites. */
object FavoritesFixtures {
    val Starred = FavoriteState(starred = true, pending = false)
    val Waiting = FavoriteState(starred = true, pending = true)

    @Suppress("LongParameterList") // a fixture with a default for each field the tests vary
    fun track(
        id: String,
        title: String = "Track $id",
        artist: String = "Mira Vale",
        albumId: String? = "al-$id",
        durationMs: Long = 225_000L,
        state: FavoriteState = Starred,
        artists: List<FavoriteArtistRef> = emptyList()
    ) = FavoriteTrack(id, title, artist, albumId, durationMs, null, state, artists)

    fun album(
        id: String,
        name: String = "Album $id",
        artist: String = "Mira Vale",
        artistId: String? = "ar-$id",
        state: FavoriteState = Starred
    ) = FavoriteAlbum(id, name, artist, 2023, null, state, artistId)

    fun artist(id: String, name: String = "Artist $id", albumCount: Int = 2, state: FavoriteState = Starred) =
        FavoriteArtist(id, name, albumCount, null, state)
}
