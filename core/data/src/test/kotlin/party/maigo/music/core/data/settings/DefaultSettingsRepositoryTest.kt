package party.maigo.music.core.data.settings

import app.cash.turbine.test
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.fakes.FakeCredentialsServerRepository
import party.maigo.music.core.data.server.ServerState
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.Server
import party.maigo.music.core.model.ServerCredentials
import party.maigo.music.core.model.ServerType
import party.maigo.music.core.model.settings.ServerBrand
import party.maigo.music.core.model.settings.SettingsServer

class DefaultSettingsRepositoryTest {
    private val servers = FakeCredentialsServerRepository().apply {
        result = AppResult.Success(ServerCredentials("https://music.example", "listener", "secret"))
    }
    private val repository = DefaultSettingsRepository(servers, AppInfo("1.2.3", 12, "15", 35, "debug"))
    private val server = Server("s", "Home", ServerType.OPEN_SUBSONIC, "gonic", "0.16.4", "1.16.1", true)

    @Test
    fun `the server comes with its id, brand, version, address and username`() = runTest {
        servers.states = flowOf(ServerState.Loading, ServerState.Present(server))

        repository.observeServer().test {
            assertNull(awaitItem())
            assertEquals(
                SettingsServer(
                    "s",
                    "Home",
                    ServerBrand.Gonic,
                    "gonic",
                    "0.16.4",
                    "https://music.example",
                    "listener"
                ),
                awaitItem()
            )
            awaitComplete()
        }
    }

    @Test
    fun `no server, a loading state or a failure give null`() = runTest {
        servers.states = flowOf(ServerState.None, ServerState.Failed(DomainError.StorageError))

        repository.observeServer().test {
            assertNull(awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `unreadable credentials give blank address and username`() = runTest {
        servers.result = AppResult.Failure(DomainError.StorageError)
        servers.states = flowOf(ServerState.Present(server))

        repository.observeServer().test {
            val shown = awaitItem()
            assertEquals("", shown?.address)
            assertEquals("", shown?.username)
            assertEquals(ServerBrand.Gonic, shown?.brand)
            awaitComplete()
        }
    }

    @Test
    fun `the app version is the version name`() {
        assertEquals("1.2.3", repository.appVersion())
    }
}
