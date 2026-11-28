package party.maigo.music.core.network.opensubsonic

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class RedirectPolicyTest {
    private fun target(base: String, location: String?): HttpUrl? {
        val baseUrl = base.toHttpUrl()
        return upgradeTarget(baseUrl, baseUrl.newBuilder().addPathSegments("rest/ping.view").build(), location)
    }

    @Test
    fun `a custom port is followed to the same port over https`() {
        assertEquals(
            "https://h:4533/",
            target("http://h:4533/", "https://h:4533/rest/ping.view?u=evil").toString()
        )
    }

    @Test
    fun `http 80 goes to https 443`() {
        assertEquals("https://h/", target("http://h/", "https://h/rest/ping.view").toString())
    }

    @Test
    fun `an uppercase host is the same host`() {
        assertEquals("https://h:4533/", target("http://h:4533/", "https://H:4533/rest/ping.view").toString())
    }

    @Test
    fun `an idn host is compared in its ascii form`() {
        val result = target("http://xn--bcher-kva.example/", "https://BÜCHER.example/rest/ping.view")
        assertEquals("https://xn--bcher-kva.example/", result.toString())
    }

    @Test
    fun `userinfo that makes another host is refused`() {
        assertNull(target("http://h/", "https://h@evil/rest/ping.view"))
        assertNull(target("http://h/", "https://h:pw@evil.example/rest/ping.view"))
    }

    @Test
    fun `a protocol relative location to another host is refused`() {
        assertNull(target("http://h/", "//evil/rest/ping.view"))
    }

    @Test
    fun `a protocol relative location to the same host stays on the request scheme and is refused`() {
        assertNull(target("http://h/", "//h/rest/ping.view"))
    }

    @Test
    fun `a single trailing slash is the same path`() {
        assertEquals(
            "https://h/navidrome",
            target("http://h/navidrome", "https://h/navidrome/rest/ping.view/").toString()
        )
    }

    @Test
    fun `only one trailing slash is ignored and other path differences are refused`() {
        assertNull(target("http://h/navidrome", "https://h/navidrome/rest/ping.view//"))
        assertNull(target("http://h/navidrome", "https://h/navidrome/rest/ping.vie"))
        assertNull(target("http://h/navidrome", "https://h/rest/ping.view"))
    }

    @Test
    fun `no location is refused`() {
        assertNull(target("http://h/", null))
    }
}
