package party.maigo.music.core.model.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerType

class ServerBrandTest {
    private fun server(type: String?, openSubsonic: Boolean = true) =
        Server("s", "Home", ServerType.OPEN_SUBSONIC, type, "1.0", "1.16.1", openSubsonic)

    @Test
    fun `navidrome and gonic are their own brand`() {
        assertEquals(ServerBrand.Navidrome, brandOf(server("navidrome")))
        assertEquals(ServerBrand.Gonic, brandOf(server("gonic")))
    }

    @Test
    fun `the type is compared without case or padding`() {
        assertEquals(ServerBrand.Navidrome, brandOf(server(" Navidrome ")))
    }

    @Test
    fun `a subsonic type is subsonic`() {
        assertEquals(ServerBrand.Subsonic, brandOf(server("subsonic")))
    }

    @Test
    fun `a server without type nor OpenSubsonic support is subsonic`() {
        assertEquals(ServerBrand.Subsonic, brandOf(server(null, openSubsonic = false)))
    }

    @Test
    fun `a blank type is no type`() {
        assertEquals(ServerBrand.Subsonic, brandOf(server("  ", openSubsonic = false)))
        assertEquals(ServerBrand.Unknown, brandOf(server("", openSubsonic = true)))
    }

    @Test
    fun `an OpenSubsonic server without type is unknown`() {
        assertEquals(ServerBrand.Unknown, brandOf(server(null, openSubsonic = true)))
    }

    @Test
    fun `airsonic and any other type are unknown`() {
        assertEquals(ServerBrand.Unknown, brandOf(server("airsonic-advanced")))
        assertEquals(ServerBrand.Unknown, brandOf(server("ampache", openSubsonic = false)))
    }

    @Test
    fun `usage totals the covers and the data`() {
        assertEquals(30L, StorageUsage(10, 20).totalBytes)
    }

    @Test
    fun `the settings server never prints its address nor its username`() {
        val text = SettingsServer("s1", "Home", ServerBrand.Gonic, "gonic", "0.16", "https://host.example", "someone")
            .toString()
        assertEquals("SettingsServer(brand=Gonic)", text)
    }
}
