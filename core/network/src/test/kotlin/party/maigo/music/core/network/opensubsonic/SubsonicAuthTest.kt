package party.maigo.music.core.network.opensubsonic

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SubsonicAuthTest {
    private val auth = SubsonicAuth()

    @Test
    fun `token is the lowercase md5 hex of password then salt`() {
        assertEquals("26719a1196d2a940705a59634eb18eab", auth.token("sesame", "c19b2d"))
    }

    @Test
    fun `each call yields a fresh 12 byte hex salt`() {
        val first = auth.newToken("sesame")
        val second = auth.newToken("sesame")
        assertNotEquals(first.salt, second.salt)
        assertTrue(Regex("[0-9a-f]{24}").matches(first.salt))
        assertEquals(auth.token("sesame", first.salt), first.token)
    }
}
