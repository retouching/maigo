package party.maigo.music

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.network.AlbumListQuery
import party.maigo.music.core.network.KnownServerOrigins
import party.maigo.music.core.network.StarKind
import party.maigo.music.core.network.di.NetworkModule
import party.maigo.music.core.network.opensubsonic.OpenSubsonicProvider
import party.maigo.music.core.network.opensubsonic.SubsonicAuth
import party.maigo.music.core.testing.TestDispatcherProvider

/** The main answers of the fake server go through the production provider and DTOs of `:core:network`. */
class FakeOpenSubsonicServerDecodingTest {
    private val fake = FakeOpenSubsonicServer()
    private lateinit var credentials: ServerCredentials

    private val provider = OpenSubsonicProvider(
        client = OkHttpClient(),
        json = NetworkModule.provideJson(),
        auth = SubsonicAuth(),
        dispatchers = TestDispatcherProvider(Dispatchers.Unconfined),
        origins = KnownServerOrigins()
    )

    @Before
    fun setUp() {
        fake.start()
        credentials = ServerCredentials(fake.baseUrl, FakeOpenSubsonicServer.USERNAME, FakeOpenSubsonicServer.PASSWORD)
    }

    @After
    fun tearDown() {
        fake.close()
    }

    private fun <T> AppResult<T>.value(): T = when (this) {
        is AppResult.Success -> value
        else -> throw AssertionError("Expected a success, got $this")
    }

    @Test
    fun theAlbumListsDecode() = runBlocking {
        val newest = provider.albumList(credentials, AlbumListQuery.Newest, size = 50, offset = 0).value()
        assertEquals(50, newest.size)
        assertTrue(newest.all { it.id.isNotEmpty() && it.name.isNotEmpty() && it.artistId != null })
        assertNotNull(newest.first().created)
        val next = provider.albumList(credentials, AlbumListQuery.Newest, size = 50, offset = 50).value()
        assertTrue(newest.map { it.id }.intersect(next.map { it.id }.toSet()).isEmpty())
    }

    @Test
    fun anEmptyLibraryDecodesAsEmptyLists() = runBlocking {
        fake.emptyLibrary = true
        assertTrue(provider.albumList(credentials, AlbumListQuery.Newest, size = 50, offset = 0).value().isEmpty())
        assertTrue(provider.artists(credentials).value().isEmpty())
        assertTrue(provider.playlists(credentials).value().isEmpty())
    }

    @Test
    fun anAlbumWithTwoDiscsDecodes() = runBlocking {
        val album = provider.album(credentials, "al-3").value()
        assertEquals("Les Heures Bleues", album.name)
        assertEquals(setOf(1, 2), album.song.mapNotNull { it.discNumber }.toSet())
        assertEquals(album.songCount, album.song.size)
        val duo = provider.album(credentials, "al-4").value().song.first { it.id == "tr-8" }
        assertEquals(listOf("ar-2", "ar-3"), duo.artists.map { it.id })
    }

    @Test
    fun theArtistsDecode() = runBlocking {
        val artists = provider.artists(credentials).value()
        assertEquals(4, artists.size)
        assertNull(artists.first { it.id == "ar-4" }.coverArt)
        val artist = provider.artist(credentials, "ar-2").value()
        assertEquals(artist.albumCount, artist.album.size)
    }

    @Test
    fun theSearchDecodes() = runBlocking {
        val result = provider.search(credentials, "heures", artistCount = 5, albumCount = 5, songCount = 5).value()
        assertEquals(listOf("Les Heures Bleues"), result.album.map { it.name })
        assertTrue(result.artist.isEmpty() && result.song.isEmpty())
    }

    @Test
    fun theRandomSongsDecodeWithTheirPlays() = runBlocking {
        val songs = provider.randomSongs(credentials, size = 100).value()
        assertEquals(100, songs.size)
        val played = songs.filter { it.playCount > 0 }
        assertEquals(setOf("tr-1", "tr-4", "tr-6", "tr-8"), played.map { it.id }.toSet())
        assertTrue(played.all { it.played != null })
    }

    @Test
    fun theStarsAndPlaylistsDecode() = runBlocking {
        provider.star(credentials, StarKind.Song, "tr-1").value()
        provider.star(credentials, StarKind.Album, "al-3").value()
        val starred = provider.starred(credentials).value()
        assertEquals(listOf("tr-1"), starred.song.map { it.id })
        assertEquals(listOf("al-3"), starred.album.map { it.id })
        assertNotNull(starred.album.first().starred)
        provider.unstar(credentials, StarKind.Song, "tr-1").value()
        assertTrue(provider.starred(credentials).value().song.isEmpty())
        val playlists = provider.playlists(credentials).value()
        assertEquals(2, playlists.size)
        val playlist = provider.playlist(credentials, playlists.first().id).value()
        assertEquals(playlist.songCount, playlist.entry.size)
        assertEquals(
            setOf("Dream Folk", "Chamber Pop", "Ambient"),
            provider.genres(credentials).value().map {
                it.value
            }.toSet()
        )
    }
}
