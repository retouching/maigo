package party.maigo.music.feature.settings

import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import party.maigo.music.core.common.AppInfo
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.session.SessionEvent
import party.maigo.music.core.data.session.SessionEvents
import party.maigo.music.core.model.DomainError
import party.maigo.music.core.model.settings.ServerBrand
import party.maigo.music.core.model.settings.StorageUsage
import party.maigo.music.core.testing.RecordingLogger
import party.maigo.music.feature.settings.fakes.FakeServerRepository
import party.maigo.music.feature.settings.fakes.FakeSettingsRepository
import party.maigo.music.feature.settings.fakes.FakeStorageRepository
import party.maigo.music.feature.settings.fakes.SettingsFixtures
import party.maigo.music.feature.settings.navigation.SettingsDestination

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)
    private val settings = FakeSettingsRepository()
    private val storage = FakeStorageRepository()
    private val servers = FakeServerRepository()
    private val session = SessionEvents(servers, RecordingLogger())
    private val handle = SavedStateHandle()

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(): SettingsViewModel {
        val viewModel = SettingsViewModel(handle, settings, storage, session, AppInfo("0.4.0", 12, "15", 35, "debug"))
        backgroundScope.launch(main) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }

    @Test
    fun `the page shows the server, its line and the version with its build`() = runTest(main) {
        val viewModel = viewModel()
        val state = viewModel.uiState.value
        assertEquals("srv", state.server?.id)
        assertEquals("Salon", state.server?.name)
        assertEquals(ServerBrand.Navidrome, state.server?.brand)
        assertEquals("Navidrome 0.58", state.server?.typeAndVersion)
        assertEquals("Navidrome 0.58, alice", state.server?.line)
        assertEquals("0.4.0", state.version)
        assertEquals(12, state.versionCode)
    }

    @Test
    fun `an unknown type keeps its reported name and a Subsonic server without a type reads Subsonic`() =
        runTest(main) {
            settings.server.value =
                SettingsFixtures.server(ServerBrand.Unknown, typeLabel = "airsonic", version = "11.0")
            val viewModel = viewModel()
            assertEquals("Airsonic 11.0, alice", viewModel.uiState.value.server?.line)
            settings.server.value = SettingsFixtures.server(ServerBrand.Subsonic, typeLabel = null, version = "6.1.6")
            runCurrent()
            assertEquals("Subsonic 6.1.6", viewModel.uiState.value.server?.typeAndVersion)
            settings.server.value = SettingsFixtures.server(ServerBrand.Unknown, typeLabel = null, version = null)
            runCurrent()
            assertEquals("", viewModel.uiState.value.server?.typeAndVersion)
            assertEquals("alice", viewModel.uiState.value.server?.line)
        }

    @Test
    fun `unreadable credentials leave the address and the username blank`() = runTest(main) {
        settings.server.value = SettingsFixtures.server(address = "", username = "")
        val viewModel = viewModel()
        assertEquals("", viewModel.uiState.value.server?.address)
        assertEquals("Navidrome 0.58", viewModel.uiState.value.server?.line)
    }

    @Test
    fun `each start measures the sizes`() = runTest(main) {
        val viewModel = viewModel()
        assertNull(viewModel.uiState.value.storage.totalBytes)
        viewModel.onAction(SettingsAction.Opened)
        runCurrent()
        assertEquals(184_000_000L, viewModel.uiState.value.storage.coversBytes)
        assertEquals(42_000_000L, viewModel.uiState.value.storage.dataBytes)
        assertEquals(226_000_000L, viewModel.uiState.value.storage.totalBytes)
        viewModel.onAction(SettingsAction.Opened)
        runCurrent()
        assertEquals(2, storage.usageCalls)
    }

    @Test
    fun `a failed measure shows no size`() = runTest(main) {
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.Opened)
        runCurrent()
        storage.usageResult = AppResult.Failure(DomainError.StorageError)
        viewModel.onAction(SettingsAction.Opened)
        runCurrent()
        assertNull(viewModel.uiState.value.storage.coversBytes)
        assertNull(viewModel.uiState.value.storage.totalBytes)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `clearing asks first, clears the server's cache, then measures again`() = runTest(main) {
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.RequestClearCache)
        runCurrent()
        assertEquals(SettingsDialog.ClearCache, viewModel.uiState.value.dialog)
        assertTrue(storage.cleared.isEmpty())
        storage.clearGate = CompletableDeferred()
        viewModel.onAction(SettingsAction.ConfirmDialog)
        runCurrent()
        assertNull(viewModel.uiState.value.dialog)
        assertTrue(viewModel.uiState.value.clearing)
        assertEquals(listOf("srv"), storage.cleared)
        storage.usageResult = AppResult.Success(StorageUsage(0L, 1_000L))
        storage.clearGate?.complete(Unit)
        runCurrent()
        assertFalse(viewModel.uiState.value.clearing)
        assertEquals(1_000L, viewModel.uiState.value.storage.totalBytes)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `cancelling a confirmation does nothing`() = runTest(main) {
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.RequestClearCache)
        viewModel.onAction(SettingsAction.DismissDialog)
        viewModel.onAction(SettingsAction.RequestSignOut)
        viewModel.onAction(SettingsAction.DismissDialog)
        runCurrent()
        assertNull(viewModel.uiState.value.dialog)
        assertTrue(storage.cleared.isEmpty())
        assertTrue(servers.signedOut.isEmpty())
    }

    @Test
    fun `a failed clearing shows the error, and its retry clears again`() = runTest(main) {
        storage.clearResult = AppResult.Failure(DomainError.StorageError)
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.RequestClearCache)
        viewModel.onAction(SettingsAction.ConfirmDialog)
        runCurrent()
        assertEquals(SettingsError.ClearCache, viewModel.uiState.value.error)
        storage.clearResult = AppResult.Success(Unit)
        viewModel.onAction(SettingsAction.RetryError)
        runCurrent()
        assertEquals(listOf("srv", "srv"), storage.cleared)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `signing out goes through SessionEvents, which sends SignedOut`() = runTest(main) {
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.RequestSignOut)
        runCurrent()
        assertEquals(SettingsDialog.SignOut, viewModel.uiState.value.dialog)
        viewModel.onAction(SettingsAction.ConfirmDialog)
        runCurrent()
        assertEquals(listOf("srv"), servers.signedOut)
        assertEquals(SessionEvent.SignedOut, session.events.first())
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `a failed sign-out shows the error and sends no event`() = runTest(main) {
        servers.signOutResult = AppResult.Failure(DomainError.StorageError)
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.RequestSignOut)
        viewModel.onAction(SettingsAction.ConfirmDialog)
        runCurrent()
        assertEquals(SettingsError.SignOut, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.signingOut)
        viewModel.onAction(SettingsAction.DismissError)
        runCurrent()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun `without a server nothing is cleared nor signed out`() = runTest(main) {
        settings.server.value = null
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.RequestClearCache)
        viewModel.onAction(SettingsAction.ConfirmDialog)
        viewModel.onAction(SettingsAction.RequestSignOut)
        viewModel.onAction(SettingsAction.ConfirmDialog)
        runCurrent()
        assertTrue(storage.cleared.isEmpty())
        assertTrue(servers.signedOut.isEmpty())
    }

    @Test
    fun `a focus from the saved state lights its row once, again for a new focus`() = runTest(main) {
        handle[SettingsDestination.FOCUS] = SettingIds.VERSION
        val viewModel = viewModel()
        assertEquals(SettingIds.VERSION, viewModel.uiState.value.focus)
        assertEquals(1, viewModel.uiState.value.focusKey)
        assertNull(handle.get<String>(SettingsDestination.FOCUS))
        handle[SettingsDestination.FOCUS] = SettingIds.VERSION
        runCurrent()
        assertEquals(2, viewModel.uiState.value.focusKey)
        handle[SettingsDestination.FOCUS] = SettingIds.CLEAR_CACHE
        runCurrent()
        assertEquals(SettingIds.CLEAR_CACHE, viewModel.uiState.value.focus)
        assertEquals(3, viewModel.uiState.value.focusKey)
    }

    @Test
    fun `an unknown focus is taken like any other and forgotten once shown`() = runTest(main) {
        handle[SettingsDestination.FOCUS] = "nope"
        val viewModel = viewModel()
        assertEquals("nope", viewModel.uiState.value.focus)
        viewModel.onAction(SettingsAction.FocusShown(1))
        runCurrent()
        assertNull(viewModel.uiState.value.focus)
    }

    @Test
    fun `the settings server never prints its address nor its username`() {
        val text = SettingsFixtures.server().toUi().toString()
        assertFalse(text.contains("alice"))
        assertFalse(text.contains("musique"))
    }

    @Test
    fun `a focus once shown is forgotten, but a newer one is kept`() = runTest(main) {
        handle[SettingsDestination.FOCUS] = SettingIds.VERSION
        val viewModel = viewModel()
        viewModel.onAction(SettingsAction.FocusShown(1))
        runCurrent()
        assertNull(viewModel.uiState.value.focus)
        assertEquals(1, viewModel.uiState.value.focusKey)
        handle[SettingsDestination.FOCUS] = SettingIds.DATA
        runCurrent()
        viewModel.onAction(SettingsAction.FocusShown(1))
        runCurrent()
        assertEquals(SettingIds.DATA, viewModel.uiState.value.focus)
        assertEquals(2, viewModel.uiState.value.focusKey)
    }
}
