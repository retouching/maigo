package party.maigo.music.feature.library.fakes

import party.maigo.music.core.model.detail.AlbumDetail
import party.maigo.music.core.model.detail.ArtistAlbum
import party.maigo.music.core.model.detail.ArtistDetail
import party.maigo.music.core.model.detail.Disc
import party.maigo.music.core.model.detail.PlaylistDetail
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.home.AlbumCard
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

    fun artistAlbum(id: String, year: Int?) = ArtistAlbum(
        card = AlbumCard(id, "Album $id", "Mira Vale", CoverArt("srv", "cv-$id"), "ar-1"),
        year = year
    )

    @Suppress("LongParameterList") // a fixture with a default for each field the tests vary
    fun artist(
        albums: List<ArtistAlbum> = listOf(artistAlbum("a1", 2019), artistAlbum("a2", 2023)),
        albumCount: Int = albums.size,
        cover: CoverArt? = CoverArt("srv", "cv-ar-1"),
        favorite: Boolean = false,
        pending: Boolean = false
    ) = ArtistDetail(
        id = "ar-1",
        name = "Mira Vale",
        albumCount = albumCount,
        cover = cover,
        favorite = favorite,
        albums = albums,
        favoritePending = pending
    )

    @Suppress("LongParameterList") // a fixture with a default for each field the tests vary
    fun playlist(
        tracks: List<TrackItem> = listOf(
            track("t1", null, showArtists = true),
            track("t2", null, showArtists = true, display = "Nils Arden", artists = listOf("ar-2"))
        ),
        owner: String? = "alice",
        songCount: Int = 32,
        durationMs: Long = (2 * 60 + 4) * 60_000L,
        cover: CoverArt? = null,
        mosaic: List<CoverArt> = listOf(CoverArt("srv", "cv-1"), CoverArt("srv", "cv-2"))
    ) = PlaylistDetail(
        id = "pl-1",
        name = "Morning commute",
        owner = owner,
        songCount = songCount,
        durationMs = durationMs,
        cover = cover,
        mosaic = mosaic,
        tracks = tracks
    )
}
