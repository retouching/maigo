package party.maigo.music.core.network

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class KnownServerOriginsTest {
    private val origins = KnownServerOrigins()

    private fun known(url: String) = origins.contains(url.toHttpUrl())

    @Test
    fun `default port and explicit default port are the same origin`() {
        origins.setSaved(listOf("https://music.example"))
        assertTrue(known("https://music.example:443/rest/ping"))
        assertFalse(known("https://music.example:444/"))
        assertFalse(known("http://music.example/"))
    }

    @Test
    fun `scheme and host case do not matter`() {
        origins.setSaved(listOf("HTTPS://Music.EXAMPLE"))
        assertTrue(known("https://music.example/"))
    }

    @Test
    fun `IPv6 origins match with and without the explicit port`() {
        origins.setSaved(listOf("http://[::1]:4533"))
        assertTrue(known("http://[::1]:4533/x"))
        assertFalse(known("http://[::1]:4534/x"))
        assertFalse(known("http://[::2]:4533/x"))
    }

    @Test
    fun `IDN hosts match their punycode form`() {
        origins.setSaved(listOf("https://bücher.example"))
        assertTrue(known("https://xn--bcher-kva.example/"))
    }

    @Test
    fun `setSaved replaces the previous set`() {
        origins.setSaved(listOf("https://a.example"))
        origins.setSaved(listOf("https://b.example"))
        assertFalse(known("https://a.example/"))
        assertTrue(known("https://b.example/"))
        origins.setSaved(emptyList())
        assertFalse(known("https://b.example/"))
    }

    @Test
    fun `a set computed before a clear is discarded`() {
        val generation = origins.generation()
        origins.clearSaved()
        origins.setSaved(listOf("https://a.example"), generation)
        assertFalse(known("https://a.example/"))
        origins.setSaved(listOf("https://a.example"), origins.generation())
        assertTrue(known("https://a.example/"))
    }

    @Test
    fun `an origin is known only while it is validated, even on failure`() = runTest {
        assertFalse(known("https://a.example/"))
        origins.whileValidating("https://a.example") { assertTrue(known("https://a.example/")) }
        assertFalse(known("https://a.example/"))
        runCatching { origins.whileValidating("https://a.example") { error("boom") } }
        assertFalse(known("https://a.example/"))
    }

    @Test
    fun `overlapping validations do not end each other`() = runTest(UnconfinedTestDispatcher()) {
        val release = CompletableDeferred<Unit>()
        val first = async { origins.whileValidating("https://a.example") { release.await() } }
        val second = async { origins.whileValidating("https://b.example") { release.await() } }
        val third = async { origins.whileValidating("https://a.example") { Unit } }
        third.await()
        assertTrue(known("https://a.example/"))
        assertTrue(known("https://b.example/"))
        release.complete(Unit)
        first.await()
        second.await()
        assertFalse(known("https://a.example/"))
        assertFalse(known("https://b.example/"))
    }
}
