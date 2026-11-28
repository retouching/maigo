package party.maigo.music.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test

class ServerCredentialsTest {
    private val credentials = ServerCredentials("https://music.example", "alice", "hunter2")

    @Test
    fun `toString masks url, username and password`() {
        val text = credentials.toString()

        assertFalse(text.contains("music.example"))
        assertFalse(text.contains("alice"))
        assertFalse(text.contains("hunter2"))
    }

    @Test
    fun `equals and hashCode compare all fields`() {
        val same = ServerCredentials("https://music.example", "alice", "hunter2")

        assertEquals(credentials, same)
        assertEquals(credentials.hashCode(), same.hashCode())
        assertNotEquals(credentials, ServerCredentials("https://music.example", "alice", "other"))
        assertNotEquals(credentials, ServerCredentials("https://music.example", "bob", "hunter2"))
        assertNotEquals(credentials, ServerCredentials("https://other.example", "alice", "hunter2"))
    }
}
