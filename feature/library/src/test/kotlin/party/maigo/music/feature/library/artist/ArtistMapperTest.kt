package party.maigo.music.feature.library.artist

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoDetailCoverItem
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.fakes.DetailFixtures.artist
import party.maigo.music.feature.library.fakes.DetailFixtures.artistAlbum

class ArtistMapperTest {
    private fun ArtistUi.ids() = rows.flatMap { listOfNotNull(it.first.id, it.second?.id) }

    @Test
    fun `the header holds the name, the album count and the round cover from the artist coverArt`() {
        val ui = artist().toUi()

        assertEquals("ar-1", ui.id)
        assertEquals("Mira Vale", ui.name)
        assertEquals(2, ui.albumCount)
        assertEquals(
            MaigoDetailArt.Artist(
                MaigoDetailCoverItem(CoverArt("srv", "cv-ar-1"), coverPlaceholderFor("cv-ar-1"))
            ),
            ui.art
        )
    }

    @Test
    fun `an artist without an image has no model and takes the gradient of its id`() {
        val ui = artist(cover = null).toUi()

        assertEquals(MaigoDetailArt.Artist(MaigoDetailCoverItem(null, coverPlaceholderFor("ar-1"))), ui.art)
    }

    @Test
    fun `albums run from the newest to the oldest year, the ones without a year last, in order on a tie`() {
        val ui = artist(
            albums = listOf(
                artistAlbum("old", 2011),
                artistAlbum("none", null),
                artistAlbum("new", 2023),
                artistAlbum("tie-a", 2019),
                artistAlbum("tie-b", 2019)
            )
        ).toUi()

        assertEquals(listOf("new", "tie-a", "tie-b", "old", "none"), ui.ids())
    }

    @Test
    fun `albums are paired two by two with a stable key, and an odd one ends alone`() {
        val ui = artist(albums = listOf(artistAlbum("a", 2020), artistAlbum("b", 2019), artistAlbum("c", 2018))).toUi()

        assertEquals(listOf("albums-a", "albums-c"), ui.rows.map { it.key })
        assertEquals("b", ui.rows[0].second?.id)
        assertNull(ui.rows[1].second)
    }

    @Test
    fun `an album card has its title, its year as text, its cover and its gradient`() {
        val album = artist(albums = listOf(artistAlbum("a", 2020), artistAlbum("b", null))).toUi().rows.single()

        assertEquals("Album a", album.first.title)
        assertEquals("2020", album.first.yearText)
        assertEquals(CoverArt("srv", "cv-a"), album.first.cover)
        assertEquals(coverPlaceholderFor("cv-a"), album.first.placeholder)
        assertEquals("", album.second?.yearText)
    }

    @Test
    fun `no albums gives no rows`() {
        assertEquals(0, artist(albums = emptyList(), albumCount = 0).toUi().rows.size)
    }

    @Test
    fun `the heart and the menu follow the star, pending included`() {
        assertEquals(MaigoFavoriteState.None, artist().toUi().favorite)
        assertEquals(MaigoFavoriteState.Favorite, artist(favorite = true).toUi().favorite)

        val pending = artist(favorite = true, pending = true).toUi()
        assertEquals(MaigoFavoriteState.Pending, pending.favorite)
        assertEquals(
            MenuTarget.Artist(
                id = "ar-1",
                name = "Mira Vale",
                albumCount = 2,
                cover = CoverArt("srv", "cv-ar-1"),
                favorite = true,
                pinned = false,
                favoritePending = true
            ),
            pending.menu.target
        )
    }
}
