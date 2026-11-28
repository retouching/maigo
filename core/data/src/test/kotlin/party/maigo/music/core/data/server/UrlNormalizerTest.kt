package party.maigo.music.core.data.server

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.DomainError

class UrlNormalizerTest {
    private fun ok(raw: String, expected: String) =
        assertEquals(AppResult.Success(expected), UrlNormalizer.normalize(raw), "for '$raw'")

    private fun invalid(raw: String) =
        assertEquals(AppResult.Failure(DomainError.InvalidUrl), UrlNormalizer.normalize(raw), "for '$raw'")

    @Test
    fun `adds https when no scheme is given`() = ok("musique.fr", "https://musique.fr")

    @Test
    fun `trims and removes the trailing slash`() = ok(" https://musique.fr/ ", "https://musique.fr")

    @Test
    fun `keeps http and the port`() = ok("http://192.168.1.10:4533", "http://192.168.1.10:4533")

    @Test
    fun `keeps a bare host and port without scheme`() = ok("nas.local:4533", "https://nas.local:4533")

    @Test
    fun `keeps the path but not its trailing slash`() = ok("https://x.fr/navidrome/", "https://x.fr/navidrome")

    @Test
    fun `keeps a typed rest segment`() = ok("https://x.fr/rest", "https://x.fr/rest")

    @Test
    fun `drops query and fragment`() = ok("https://x.fr/app/?a=b#top", "https://x.fr/app")

    @Test
    fun `lowercases the scheme`() = ok("HTTPS://x.fr", "https://x.fr")

    @Test
    fun `rejects other schemes`() = invalid("ftp://x")

    @Test
    fun `rejects an empty host`() {
        invalid("https://")
        invalid("https:///path")
        invalid("")
        invalid("   ")
    }

    @Test
    fun `rejects credentials in the url`() {
        invalid("https://user:pass@x.fr")
        invalid("user@x.fr")
    }

    @Test
    fun `rejects spaces in the host`() = invalid("my server.fr")

    @Test
    fun `rejects single slash and doubled schemes`() {
        invalid("http:/x.fr")
        invalid("https:/x.fr")
        invalid("https://http://x.fr")
    }

    @Test
    fun `validates the port`() {
        ok("x.fr:443", "https://x.fr:443")
        invalid("x.fr:")
        invalid("x.fr:0")
        invalid("x.fr:65536")
        invalid("x.fr:99999999999")
        invalid("x.fr:80a")
    }

    @Test
    fun `lowercases the host`() = ok("https://Musique.FR/Navidrome", "https://musique.fr/Navidrome")

    @Test
    fun `converts an international host to ascii`() = ok("https://musiqué.fr", "https://xn--musiqu-gva.fr")

    @Test
    fun `accepts underscores in the host and ipv6 literals`() {
        ok("nas_1.local", "https://nas_1.local")
        ok("http://[::1]:4533", "http://[::1]:4533")
    }

    @Test
    fun `rejects illegal characters in the path`() {
        invalid("https://x.fr/my music")
        invalid("https://x.fr/a\\b")
        invalid("https://x.fr/<x>")
    }

    @Test
    fun `ignores a url inside the query`() {
        ok("https://x.fr/app?next=http://y", "https://x.fr/app")
        ok("https://x.fr#http://y", "https://x.fr")
    }

    @Test
    fun `normalizes leading zeros in the port`() = ok("x.fr:00443", "https://x.fr:443")

    @Test
    fun `strips a single trailing dot from the host`() {
        ok("https://x.fr./app", "https://x.fr/app")
        invalid("https://x.fr..")
        invalid("https://./app")
    }
}
