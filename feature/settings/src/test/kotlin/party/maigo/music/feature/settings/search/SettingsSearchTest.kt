package party.maigo.music.feature.settings.search

import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.testing.TestDispatcherProvider

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsSearchTest {
    private val scheduler = TestCoroutineScheduler()
    private val main = StandardTestDispatcher(scheduler)

    private val french = persistentListOf(
        SearchableSetting("address", "Adresse", "Serveur", MaigoIcons.Globe),
        SearchableSetting("type-version", "Type et version", "Serveur", MaigoIcons.Server),
        SearchableSetting("data", "Données", "Stockage", MaigoIcons.Database),
        SearchableSetting("clear-cache", "Vider le cache", "Stockage", MaigoIcons.Trash),
        SearchableSetting("version", "Version", "À propos", MaigoIcons.Tag)
    )

    @Before
    fun setUp() = Dispatchers.setMain(main)

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun ids(query: String) = searchSettings(french, query).map { it.id }

    @Test
    fun `a part of a word finds every label holding it, in page order, case ignored`() {
        assertEquals(listOf("type-version", "version"), ids("VER"))
    }

    @Test
    fun `accents are ignored on both sides`() {
        assertEquals(listOf("data"), ids("donnees"))
        assertEquals(listOf("data"), ids("DONNÉES"))
        assertEquals(listOf("clear-cache"), ids("vidér"))
    }

    @Test
    fun `every word must be found, in any order`() {
        assertEquals(listOf("clear-cache"), ids("cache vider"))
        assertEquals(emptyList<String>(), ids("cache version"))
    }

    @Test
    fun `a blank query finds nothing and the section name is not searched`() {
        assertEquals(emptyList<String>(), ids("   "))
        assertEquals(emptyList<String>(), ids("stockage"))
    }

    @Test
    fun `the view model gives the results of the trimmed query, and no result only for a real query`() = runTest(main) {
        val viewModel = SettingsSearchViewModel(TestDispatcherProvider(main))
        backgroundScope.launch(main) { viewModel.uiState.collect {} }
        viewModel.onAction(SettingsSearchAction.SettingsChanged(french))
        runCurrent()
        assertTrue(viewModel.uiState.value.results.isEmpty())
        assertFalse(viewModel.uiState.value.noResult)
        viewModel.onAction(SettingsSearchAction.QueryChanged(" ver "))
        runCurrent()
        assertEquals("ver", viewModel.uiState.value.query)
        assertEquals(listOf("type-version", "version"), viewModel.uiState.value.results.map { it.id })
        viewModel.onAction(SettingsSearchAction.QueryChanged("thème"))
        runCurrent()
        assertTrue(viewModel.uiState.value.noResult)
    }
}
