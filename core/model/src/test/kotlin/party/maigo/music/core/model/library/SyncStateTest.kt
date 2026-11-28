package party.maigo.music.core.model.library

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.DomainError

class SyncStateTest {
    @Test
    fun `running states are equal when phase and count match`() {
        assertEquals(SyncState.Running(SyncPhase.TRACKS, 500), SyncState.Running(SyncPhase.TRACKS, 500))
        assertNotEquals(SyncState.Running(SyncPhase.TRACKS, 500), SyncState.Running(SyncPhase.TRACKS, 501))
        assertNotEquals(SyncState.Running(SyncPhase.TRACKS, 500), SyncState.Running(SyncPhase.ALBUMS, 500))
    }

    @Test
    fun `failed states compare error and first sync flag`() {
        val failed = SyncState.Failed(DomainError.Timeout, firstSync = true)

        assertEquals(SyncState.Failed(DomainError.Timeout, firstSync = true), failed)
        assertNotEquals(SyncState.Failed(DomainError.Timeout, firstSync = false), failed)
        assertNotEquals(SyncState.Failed(DomainError.Unauthorized, firstSync = true), failed)
        assertNotEquals(SyncState.Idle, failed)
    }

    @Test
    fun `phases are declared in sync order`() {
        assertEquals(
            listOf(SyncPhase.ARTISTS, SyncPhase.ALBUMS, SyncPhase.TRACKS, SyncPhase.PLAYLISTS),
            SyncPhase.entries
        )
    }

    @Test
    fun `toString carries no catalog data`() {
        val text = SyncState.Running(SyncPhase.ALBUMS, 12).toString()

        assertFalse(text.contains("http"))
        assertEquals("Running(phase=ALBUMS, count=12)", text)
    }
}
