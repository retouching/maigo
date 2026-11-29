package party.maigo.music.feature.library.tab

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.library.PinKind
import party.maigo.music.feature.library.fakes.LibraryFixtures.albumItem
import party.maigo.music.feature.library.fakes.LibraryFixtures.artistItem
import party.maigo.music.feature.library.fakes.LibraryFixtures.pin
import party.maigo.music.feature.library.fakes.LibraryFixtures.playlistItem
import party.maigo.music.feature.library.fakes.LibraryFixtures.trackItem

class LibraryMapperTest {
    @Test
    fun `an album row keeps its key, names « artist, year » and leaves out an unknown year`() {
        val row = albumItem("al-1", year = 2021).toRow() as LibraryRowUi.Album
        assertEquals("album-al-1", row.key)
        assertEquals("Mira Vale, 2021", row.listSubtitle)
        assertEquals(coverPlaceholderFor("cv-al-1"), row.placeholder)
        val target = row.menu.menu.target as MenuTarget.Album
        assertEquals("ar-1", target.artistId)
        assertFalse(target.pinned)

        assertEquals("Mira Vale", (albumItem("al-2", year = null).toRow() as LibraryRowUi.Album).listSubtitle)
        assertEquals("Mira Vale", (albumItem("al-3", year = 0).toRow() as LibraryRowUi.Album).listSubtitle)
        assertEquals("2020", (albumItem("al-4", artist = "", year = 2020).toRow() as LibraryRowUi.Album).listSubtitle)
    }

    @Test
    fun `an artist without image takes the gradient of its id, its menu counts its albums`() {
        val row = artistItem("ar-1", albums = 4).toRow() as LibraryRowUi.Artist
        assertEquals("artist-ar-1", row.key)
        assertNull(row.cover)
        assertEquals(coverPlaceholderFor("ar-1"), row.placeholder)
        assertEquals(LibraryMenuSubtitle.Albums(4), row.menu.subtitle)
    }

    @Test
    fun `a playlist without owner names only its tracks`() {
        val row = playlistItem("pl-1", owner = " ", songs = 7).toRow() as LibraryRowUi.Playlist
        assertEquals("playlist-pl-1", row.key)
        assertNull(row.owner)
        assertEquals(LibraryMenuSubtitle.Tracks(7, null), row.menu.subtitle)
    }

    @Test
    fun `a track row carries its duration, heart and track menu`() {
        val row = trackItem("tr-1", favorite = true).toRow() as LibraryRowUi.Track
        assertEquals("track-tr-1", row.key)
        assertEquals("3:42", row.durationText)
        assertEquals("Mira Vale", row.artists)
        assertEquals(MaigoFavoriteState.Favorite, row.favorite)
        assertTrue(row.menu.menu.target is MenuTarget.Track)
        assertEquals(LibraryMenuSubtitle.Text("Mira Vale"), row.menu.subtitle)
    }

    @Test
    fun `a pin opens its kind and its menu starts pinned`() {
        val album = pin("al-9").toTile()
        assertEquals("pin-album-al-9", album.key)
        assertTrue((album.menu.menu.target as MenuTarget.Album).pinned)
        assertEquals(LibraryMenuSubtitle.Text("Mira Vale"), album.menu.subtitle)

        val playlist = pin("pl-1", PinKind.Playlist, subtitle = "alice").toTile()
        assertEquals(PinKind.Playlist, playlist.kind)
        assertEquals("alice", (playlist.menu.menu.target as MenuTarget.Playlist).owner)
        assertEquals(LibraryMenuSubtitle.PlaylistLabel, playlist.menu.subtitle)
    }
}
