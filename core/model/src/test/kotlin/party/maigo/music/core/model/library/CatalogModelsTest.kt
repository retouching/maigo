package party.maigo.music.core.model.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class CatalogModelsTest {
    @Test
    fun `optional track fields default to null and links to empty`() {
        val track = Track(id = "t1", albumId = "a1", title = "Song", displayArtist = "Band", durationMs = 1_000L)

        assertNull(track.playedAt)
        assertNull(track.starredAt)
        assertNull(track.coverArtId)
        assertNull(track.year)
        assertEquals(0, track.playCount)
        assertTrue(track.artists.isEmpty())
    }

    @Test
    fun `album keeps artist links with their role`() {
        val album = Album(
            id = "a1",
            name = "Album",
            displayArtist = "Band",
            artists = listOf(ArtistLink("r1", ArtistRole.ALBUM_ARTIST), ArtistLink("r2", ArtistRole.ARTIST))
        )

        assertEquals(listOf(ArtistRole.ALBUM_ARTIST, ArtistRole.ARTIST), album.artists.map { it.role })
        assertNull(album.starredAt)
        assertEquals(0, album.playCount)
    }

    @Test
    fun `artist and playlist have minimal defaults`() {
        assertNull(Artist(id = "r1", name = "Band").coverArtId)
        assertNull(Playlist(id = "p1", name = "Mix").changedAt)
    }

    @Test
    fun `library counts start at zero`() {
        assertEquals(LibraryCounts(0, 0, 0, 0, 0), LibraryCounts())
    }
}
