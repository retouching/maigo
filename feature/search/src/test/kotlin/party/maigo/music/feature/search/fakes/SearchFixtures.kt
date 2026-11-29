package party.maigo.music.feature.search.fakes

import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.search.SearchAlbum
import party.maigo.music.core.model.search.SearchArtist
import party.maigo.music.core.model.search.SearchArtistRef
import party.maigo.music.core.model.search.SearchResults
import party.maigo.music.core.model.search.SearchTrack

/** Invented results. */
object SearchFixtures {
    fun track(
        id: String,
        title: String = "Song $id",
        artist: String = "Mira Vale",
        year: Int? = null,
        artists: List<SearchArtistRef> = emptyList()
    ) = SearchTrack(
        id = id,
        title = title,
        artist = artist,
        albumId = "al-$id",
        durationMs = 213_000L,
        year = year,
        cover = CoverArt("srv", "cv-$id"),
        artists = artists
    )

    fun artist(id: String, name: String = "Artist $id") = SearchArtist(id, name, albumCount = 2, cover = null)

    fun album(
        id: String,
        name: String = "Album $id",
        artist: String = "Lune Rousse",
        year: Int? = 2023,
        artistId: String? = null
    ) = SearchAlbum(id, name, artist, year, CoverArt("srv", "cv-$id"), artistId)

    fun results(
        tracks: List<SearchTrack> = emptyList(),
        artists: List<SearchArtist> = emptyList(),
        albums: List<SearchAlbum> = emptyList()
    ) = SearchResults(tracks, artists, albums, isServerPending = false)
}
