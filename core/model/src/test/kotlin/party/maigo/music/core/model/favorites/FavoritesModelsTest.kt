package party.maigo.music.core.model.favorites

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.home.CoverArt

class FavoritesModelsTest {
    @Test
    fun `the latest favorites come first by default`() {
        assertEquals(FavoritesSort.RecentlyAdded, FavoritesSort.Default)
        assertEquals(listOf(FavoritesSort.RecentlyAdded, FavoritesSort.AToZ), FavoritesSort.entries)
    }

    @Test
    fun `an item without a star or a pending change is not starred`() {
        assertFalse(FavoriteState.NotStarred.starred)
        assertFalse(FavoriteState.NotStarred.pending)
    }

    @Test
    fun `an empty summary counts nothing`() {
        assertEquals(FavoritesSummary(count = 0, durationMs = 0L), FavoritesSummary.Empty)
    }

    @Test
    fun `the three kinds carry a star`() {
        assertEquals(listOf(FavoriteKind.Track, FavoriteKind.Album, FavoriteKind.Artist), FavoriteKind.entries)
        val state = FavoriteState(starred = true, pending = true)
        val cover = CoverArt("s", "c1")

        assertEquals(state, FavoriteTrack("t1", "Song", "Band", "al1", 1_000L, cover, state).state)
        assertEquals(state, FavoriteAlbum("al1", "Album", "Band", 2020, cover, state).state)
        assertEquals(state, FavoriteArtist("ar1", "Band", 3, null, state).state)
    }
}
