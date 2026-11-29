package party.maigo.music.feature.library.playlist

import kotlinx.collections.immutable.persistentListOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoDetailCoverItem
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.feature.library.detail.DetailDuration
import party.maigo.music.feature.library.detail.DetailMeta
import party.maigo.music.feature.library.fakes.DetailFixtures.playlist
import party.maigo.music.feature.library.fakes.DetailFixtures.track

class PlaylistMapperTest {
    @Test
    fun `the header holds the name, the owner and the meta without a year`() {
        val ui = playlist().toUi()

        assertEquals("pl-1", ui.id)
        assertEquals("Morning commute", ui.title)
        assertEquals("alice", ui.owner)
        assertEquals(DetailMeta(null, 32, DetailDuration(2, 4)), ui.meta)
    }

    @Test
    fun `without a cover of its own the art is the mosaic of the first covers`() {
        val ui = playlist().toUi()

        assertEquals(
            MaigoDetailArt.Playlist(
                persistentListOf(
                    MaigoDetailCoverItem(CoverArt("srv", "cv-1"), coverPlaceholderFor("cv-1")),
                    MaigoDetailCoverItem(CoverArt("srv", "cv-2"), coverPlaceholderFor("cv-2"))
                ),
                coverPlaceholderFor("pl-1")
            ),
            ui.art
        )
    }

    @Test
    fun `the cover of the server replaces the mosaic`() {
        val ui = playlist(cover = CoverArt("srv", "pl-cover")).toUi()

        assertEquals(
            MaigoDetailArt.PlaylistCover(
                MaigoDetailCoverItem(CoverArt("srv", "pl-cover"), coverPlaceholderFor("pl-cover"))
            ),
            ui.art
        )
    }

    @Test
    fun `no cover at all falls back on the gradient of the playlist id`() {
        val ui = playlist(mosaic = emptyList()).toUi()

        assertEquals(MaigoDetailArt.Playlist(persistentListOf(), coverPlaceholderFor("pl-1")), ui.art)
    }

    @Test
    fun `a row has its cover, its artist, its duration and its heart`() {
        val ui = playlist(
            tracks = listOf(track("t1", null, showArtists = true, favorite = true, pending = true))
        ).toUi()
        val row = ui.rows.single()

        assertEquals("Song t1", row.title)
        assertEquals("Mira Vale", row.artists)
        assertEquals("3:42", row.durationText)
        assertEquals(MaigoFavoriteState.Pending, row.favorite)
        assertEquals(CoverArt("srv", "cv-al-1"), row.cover)
        assertEquals(coverPlaceholderFor("cv-al-1"), row.placeholder)
    }

    @Test
    fun `a track without an artist text has no artist line`() {
        val ui = playlist(
            tracks = listOf(track("t1", null, showArtists = false), track("t2", null, display = ""))
        ).toUi()

        assertNull(ui.rows[0].artists)
        assertNull(ui.rows[1].artists)
    }

    @Test
    fun `a track twice in the playlist gets two distinct keys`() {
        val ui = playlist(tracks = listOf(track("t1", null), track("t2", null), track("t1", null))).toUi()

        assertEquals(3, ui.rows.map { it.key }.toSet().size)
    }

    @Test
    fun `the track menu opens its album and its artist, and has no album artist to fall back on`() {
        val ui = playlist(tracks = listOf(track("t1", null, artists = emptyList()), track("t2", null))).toUi()

        assertEquals(0, ui.rows[0].menu.artists.size)
        assertEquals(listOf(MaigoMenuArtist("ar-1", "Mira Vale")), ui.rows[1].menu.artists)
        assertEquals("al-1", (ui.rows[1].menu.target as MenuTarget.Track).albumId)
    }

    @Test
    fun `the menu is the playlist one, never starred`() {
        val ui = playlist(cover = CoverArt("srv", "pl-cover")).toUi()

        assertEquals(
            MenuTarget.Playlist("pl-1", "Morning commute", "alice", 32, CoverArt("srv", "pl-cover"), pinned = false),
            ui.menu.target
        )
    }

    @Test
    fun `a playlist without an owner has none`() {
        assertNull(playlist(owner = null).toUi().owner)
        assertNull(playlist(owner = " ").toUi().owner)
    }
}
