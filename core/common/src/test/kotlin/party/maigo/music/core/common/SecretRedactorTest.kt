package party.maigo.music.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SecretRedactorTest {
    @Test
    fun `redacts query parameters, auth headers, and registered secrets`() {
        val redactor = SecretRedactor { listOf("super-secret-token") }

        val raw =
            "GET https://music.example/rest/ping.view?u=alice&t=abc123&s=xyz&p=enc:deadbeef " +
                "Authorization: Bearer super-secret-token"
        val redacted = redactor.redact(raw)

        assertEquals(
            "GET https://music.example/rest/ping.view?u=[REDACTED]&t=[REDACTED]&s=[REDACTED]&p=[REDACTED] " +
                "Authorization: [REDACTED]",
            redacted
        )
    }

    @Test
    fun `redacts t, s and p in a full server url`() {
        val redacted =
            SecretRedactor().redact(
                "https://music.example/rest/ping.view?u=alice&v=1.16.1&t=tok&s=salt&p=hunter2&f=json"
            )

        assertEquals(
            "https://music.example/rest/ping.view?u=[REDACTED]&v=1.16.1&t=[REDACTED]&s=[REDACTED]&p=[REDACTED]&f=json",
            redacted
        )
    }

    @Test
    fun `redacts a server url registered as a literal secret`() {
        val redactor = SecretRedactor { listOf("https://music.example") }

        assertEquals("Connecting to [REDACTED]/rest", redactor.redact("Connecting to https://music.example/rest"))
    }

    @Test
    fun `redacts the username in a query, whatever the name or case`() {
        assertEquals(
            "?U=[REDACTED]&username=[REDACTED]&v=1",
            SecretRedactor().redact("?U=alice&username=bob&v=1")
        )
    }
}
