package party.maigo.music.feature.library.album

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.detail.Disc
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.detail.DetailDuration
import party.maigo.music.feature.library.detail.DetailMeta
import party.maigo.music.feature.library.detail.durationOf
import party.maigo.music.feature.library.detail.trackDurationText
import party.maigo.music.feature.library.fakes.DetailFixtures.album
import party.maigo.music.feature.library.fakes.DetailFixtures.track

class AlbumMapperTest {
    private fun AlbumUi.tracks() = rows.filterIsInstance<AlbumRowUi.Track>()

    @Test
    fun `the header holds the name, the artist link, the meta numbers and the cover gradient`() {
        val ui = album().toUi()

        assertEquals("al-1", ui.id)
        assertEquals("Les Heures Bleues", ui.title)
        assertEquals("Mira Vale", ui.artistName)
        assertEquals("ar-1", ui.artistId)
        assertEquals(CoverArt("srv", "cv-al-1"), ui.cover)
        assertEquals(coverPlaceholderFor("cv-al-1"), ui.placeholder)
        assertEquals(DetailMeta(2024, 12, DetailDuration(0, 52)), ui.meta)
    }

    @Test
    fun `an album without a cover takes the gradient of its id and one without artist has no link`() {
        val ui = album(artistId = null).copy(cover = null, displayArtist = "").toUi()

        assertEquals(coverPlaceholderFor("al-1"), ui.placeholder)
        assertNull(ui.artistName)
        assertNull(ui.artistId)
        assertNull(ui.menu.target.let { it as MenuTarget.Album }.artistId)
    }

    @Test
    fun `durations round to the minute and switch to hours past one hour`() {
        assertEquals(DetailDuration(0, 52), durationOf(52 * 60_000L + 29_000L))
        assertEquals(DetailDuration(0, 53), durationOf(52 * 60_000L + 30_000L))
        assertEquals(DetailDuration(2, 4), durationOf((2 * 60 + 4) * 60_000L))
        assertEquals(DetailDuration(1, 0), durationOf(60 * 60_000L))
        assertEquals(DetailDuration(0, 0), durationOf(0L))
    }

    @Test
    fun `track durations read minutes and seconds, then hours`() {
        assertEquals("3:42", trackDurationText(222_000L))
        assertEquals("0:05", trackDurationText(5_400L))
        assertEquals("12:00", trackDurationText(720_000L))
        assertEquals("1:02:03", trackDurationText(3_723_000L))
    }

    @Test
    fun `a single disc has no disc header`() {
        val ui = album().toUi()

        assertEquals(listOf("track-t1", "track-t2"), ui.rows.map { it.key })
    }

    @Test
    fun `several discs get a header each and the numbers start again at 1`() {
        val ui = album(
            discs = listOf(
                Disc(1, listOf(track("t1", 1), track("t2", 2))),
                Disc(2, listOf(track("t3", 1), track("t4", null)))
            )
        ).toUi()

        assertEquals(listOf("disc-1", "track-t1", "track-t2", "disc-2", "track-t3", "track-t4"), ui.rows.map { it.key })
        assertEquals(2, assertInstanceOf(AlbumRowUi.Disc::class.java, ui.rows[3]).number)
        assertEquals(listOf(1, 2, 1, 2), ui.tracks().map { it.number })
    }

    @Test
    fun `a track row names its artists only when they differ and formats its duration`() {
        val ui = album(
            discs = listOf(
                Disc(1, listOf(track("t1", 1), track("t2", 2, display = "Mira Vale, Nils Arden", showArtists = true)))
            )
        ).toUi()

        assertEquals(listOf(null, "Mira Vale, Nils Arden"), ui.tracks().map { it.artists })
        assertEquals(listOf("3:42", "3:42"), ui.tracks().map { it.durationText })
        assertEquals("Song t1", ui.tracks().first().title)
    }

    @Test
    fun `a favorite waiting to be sent is gray with a clock on the header and the row`() {
        val ui = album(
            favorite = true,
            pending = true,
            discs = listOf(
                Disc(
                    1,
                    listOf(
                        track("t1", 1, favorite = true, pending = true),
                        track("t2", 2, favorite = true),
                        track("t3", 3, favorite = false, pending = true),
                        track("t4", 4)
                    )
                )
            )
        ).toUi()

        assertEquals(MaigoFavoriteState.Pending, ui.favorite)
        assertEquals(
            listOf(
                MaigoFavoriteState.Pending,
                MaigoFavoriteState.Favorite,
                MaigoFavoriteState.None,
                MaigoFavoriteState.None
            ),
            ui.tracks().map { it.favorite }
        )
        assertEquals(MaigoFavoriteState.Favorite, album(favorite = true).toUi().favorite)
        assertEquals(MaigoFavoriteState.None, album(favorite = false, pending = true).toUi().favorite)
    }

    @Test
    fun `the album menu targets the album with its artist and its star`() {
        val menu = album(favorite = true, pending = true).toUi().menu

        assertEquals(
            MenuTarget.Album(
                id = "al-1",
                name = "Les Heures Bleues",
                artist = "Mira Vale",
                artistId = "ar-1",
                cover = CoverArt("srv", "cv-al-1"),
                favorite = true,
                pinned = false,
                favoritePending = true
            ),
            menu.target
        )
        assertEquals("Mira Vale", menu.subtitle)
        assertEquals(emptyList<MaigoMenuArtist>(), menu.artists)
    }

    @Test
    fun `a track menu targets the track and offers its artist`() {
        val menu = album(discs = listOf(Disc(1, listOf(track("t1", 1, favorite = true))))).toUi().tracks().single().menu

        assertEquals(
            MenuTarget.Track(
                id = "t1",
                title = "Song t1",
                artists = listOf(ArtistLink("ar-1", ArtistRole.ARTIST)),
                albumId = "al-1",
                cover = CoverArt("srv", "cv-al-1"),
                favorite = true,
                favoritePending = false
            ),
            menu.target
        )
        assertEquals("Mira Vale", menu.subtitle)
        assertEquals(listOf(MaigoMenuArtist("ar-1", "Mira Vale")), menu.artists)
    }

    @Test
    fun `a track with several artists offers the ones the cache can name`() {
        val named = track(
            "t1",
            1,
            artists = listOf("ar-1", "ar-2", "ar-3"),
            display = "Mira Vale, Nils Arden, Odalys",
            showArtists = true,
            names = mapOf("ar-1" to "Mira Vale", "ar-3" to "Odalys")
        )
        val unnamed = track("t2", 2, artists = listOf("ar-1", "ar-2"), display = "Mira Vale, Nils Arden")
        val ui = album(discs = listOf(Disc(1, listOf(named, unnamed)))).toUi()

        assertEquals(
            listOf(MaigoMenuArtist("ar-1", "Mira Vale"), MaigoMenuArtist("ar-3", "Odalys")),
            ui.tracks()[0].menu.artists
        )
        // No name known at all: the first artist still opens, under the generic label.
        assertEquals(listOf(MaigoMenuArtist("ar-1", "Mira Vale, Nils Arden")), ui.tracks()[1].menu.artists)
    }

    @Test
    fun `a track without its own artist links opens the album artist`() {
        val ui = album(discs = listOf(Disc(1, listOf(track("t1", 1, artists = emptyList()))))).toUi()

        assertEquals(listOf(MaigoMenuArtist("ar-1", "Mira Vale")), ui.tracks().single().menu.artists)
        val noArtist = album(artistId = null, discs = listOf(Disc(1, listOf(track("t1", 1, artists = emptyList())))))
        assertEquals(emptyList<MaigoMenuArtist>(), noArtist.toUi().tracks().single().menu.artists)
    }
}
