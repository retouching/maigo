package party.maigo.music.feature.library.fakes

import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.Disc
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole

/** Invented albums and tracks. */
object DetailFixtures {
    @Suppress("LongParameterList") // a fixture with a default for each field the tests vary
    fun track(
        id: String,
        number: Int?,
        durationMs: Long = 222_000L,
        artists: List<String> = listOf("ar-1"),
        display: String = "Mira Vale",
        showArtists: Boolean = false,
        favorite: Boolean = false,
        pending: Boolean = false,
        names: Map<String, String> = emptyMap()
    ) = TrackItem(
        id = id,
        title = "Song $id",
        number = number,
        artists = artists.map { ArtistLink(it, ArtistRole.ARTIST) },
        displayArtist = display,
        showArtists = showArtists,
        durationMs = durationMs,
        favorite = favorite,
        albumId = "al-1",
        cover = CoverArt("srv", "cv-al-1"),
        favoritePending = pending,
        artistNames = names
    )

    @Suppress("LongParameterList") // a fixture with a default for each field the tests vary
    fun album(
        discs: List<Disc> = listOf(Disc(1, listOf(track("t1", 1), track("t2", 2)))),
        year: Int? = 2024,
        songCount: Int = 12,
        durationMs: Long = 52 * 60_000L,
        favorite: Boolean = false,
        pending: Boolean = false,
        artistId: String? = "ar-1"
    ) = AlbumDetail(
        id = "al-1",
        name = "Les Heures Bleues",
        artist = artistId?.let { ArtistLink(it, ArtistRole.ALBUM_ARTIST) },
        displayArtist = "Mira Vale",
        year = year,
        songCount = songCount,
        durationMs = durationMs,
        cover = CoverArt("srv", "cv-al-1"),
        favorite = favorite,
        discs = discs,
        favoritePending = pending
    )
}
