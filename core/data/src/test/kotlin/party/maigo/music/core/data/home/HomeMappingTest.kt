package party.maigo.music.core.data.home

import org.junit.Assert.assertEquals
import org.junit.Test
import party.maigo.music.core.database.entity.HomeListType
import party.maigo.music.core.network.opensubsonic.dto.AlbumDto
import party.maigo.music.core.network.opensubsonic.dto.ArtistRefDto
import party.maigo.music.core.network.opensubsonic.dto.SongDto

class HomeMappingTest {
    private fun song(id: String, playCount: Long = 0, played: String? = null) =
        SongDto(id = id, title = "T $id", playCount = playCount, played = played)

    private fun ids(songs: List<SongDto>) = songs.map { it.id }

    @Test
    fun `played songs come first by last play date then the unplayed ones in server order`() {
        val songs = listOf(
            song("u1"),
            song("old", playCount = 9, played = "2026-01-01T00:00:00Z"),
            song("u2"),
            song("new", playCount = 1, played = "2026-11-20T10:00:00Z"),
            song("mid", playCount = 5, played = "2026-06-01T00:00:00Z")
        )
        assertEquals(listOf("new", "mid", "old", "u1", "u2"), ids(HomeMapping.quickPicks(songs, limit = 10)))
    }

    @Test
    fun `without a play date played songs are ordered by play count and follow the dated ones`() {
        val songs = listOf(
            song("few", playCount = 2),
            song("dated", playCount = 1, played = "2026-03-01T00:00:00Z"),
            song("many", playCount = 7),
            song("tie-a", playCount = 2)
        )
        assertEquals(listOf("dated", "many", "few", "tie-a"), ids(HomeMapping.quickPicks(songs, limit = 10)))
    }

    @Test
    fun `an unparsable play date counts as absent`() {
        val songs = listOf(song("bad", playCount = 1, played = "yesterday"), song("ok", 1, "2026-03-01T00:00:00Z"))
        assertEquals(listOf("ok", "bad"), ids(HomeMapping.quickPicks(songs, limit = 10)))
    }

    @Test
    fun `duplicates are dropped and the list is cut at the limit`() {
        val songs = listOf(song("a"), song("b", 1), song("a", 3), song("c"), song("d"))
        assertEquals(listOf("b", "a", "c"), ids(HomeMapping.quickPicks(songs, limit = 3)))
    }

    @Test
    fun `an account with no listen keeps the server order`() {
        val songs = (1..30).map { song("s$it") }
        assertEquals((1..25).map { "s$it" }, ids(HomeMapping.quickPicks(songs)))
    }

    @Test
    fun `a song with a play date but a play count of 0 counts as unplayed`() {
        val songs = listOf(song("u1"), song("ghost", playCount = 0, played = "2026-11-20T10:00:00Z"), song("p", 1))
        assertEquals(listOf("p", "u1", "ghost"), ids(HomeMapping.quickPicks(songs, limit = 10)))
    }

    @Test
    fun `stored lists cut new albums at 70 and latest at 50 and drop the frequent list`() {
        val frequent = listOf(album("f1", "x"))
        val newest = (1..300).map { album("n$it", "x") }
        val stored = HomeMapping.storedLists(
            mapOf(HomeListType.FREQUENT to frequent, HomeListType.NEWEST to newest, HomeListType.RECENT to emptyList())
        )
        assertEquals((1..70).map { "n$it" }, stored.getValue(HomeListType.NEWEST).map { it.id })
        assertEquals((1..50).map { "n$it" }, stored.getValue(HomeListType.LATEST).map { it.id })
        assertEquals(setOf(HomeListType.NEWEST, HomeListType.LATEST, HomeListType.RECENT), stored.keys)
    }

    @Test
    fun `an empty answer gives no pick`() {
        assertEquals(emptyList<SongDto>(), HomeMapping.quickPicks(emptyList()))
    }

    private fun album(id: String, vararg artists: String, artistId: String? = null) = AlbumDto(
        id = id,
        artistId = artistId,
        artists = artists.map { ArtistRefDto(it, "n-$it") }
    )

    @Test
    fun `top artists are the first artist of each album in order of appearance`() {
        val frequent = listOf(
            album("a1", "x", "y"),
            album("a2", "z"),
            album("a3", "x"),
            album("a4", artistId = "w"),
            album("a5")
        )
        assertEquals(listOf("x", "z", "w"), HomeMapping.topArtistIds(frequent))
    }

    @Test
    fun `latest albums are the newest ones by a top artist in server order`() {
        val newest = listOf(
            album("n1", "q"),
            album("n2", "x"),
            album("n3", "y", "x"),
            album("n4", artistId = "z"),
            album("n5")
        )
        assertEquals(listOf("n2", "n4"), HomeMapping.latestAlbums(newest, setOf("x", "z")).map { it.id })
        assertEquals(emptyList<AlbumDto>(), HomeMapping.latestAlbums(newest, emptySet()))
    }
}
