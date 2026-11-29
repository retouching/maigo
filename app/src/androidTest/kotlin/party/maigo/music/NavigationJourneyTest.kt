package party.maigo.music

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.feature.favorites.FavoritesTags
import party.maigo.music.feature.favorites.R as FavoritesR
import party.maigo.music.feature.home.R as HomeR
import party.maigo.music.feature.library.R as LibraryR
import party.maigo.music.feature.library.detail.DetailTags
import party.maigo.music.feature.library.tab.LibraryTags
import party.maigo.music.feature.settings.SettingsTags

/**
 * Journeys of the shell against the fake server: the home cards open the album and artist pages, each tab keeps its
 * stack, the gear opens the settings under the bar, the home tiles open the favorites and the filtered library, and
 * the quick picks put the tracks played before the others.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class NavigationJourneyTest : AppJourneyTest() {
    private fun waitForHome() = waitForTag(FakeOpenSubsonicServer.TRACK_TILE_TAG)

    private fun waitForAlbumPage(title: String) {
        waitForTag(DetailTags.LIST)
        waitFor(hasText(title))
    }

    /** The « … » button of the track row showing [title]; the row's own tag is internal to the design system. */
    private fun moreOf(title: String) = hasContentDescription(text(DesignR.string.maigo_more_actions)) and
        hasAnyAncestor(hasTestTag(TRACK_ROW) and hasAnyDescendant(hasText(title)))

    private fun entry(label: String) = hasText(label) and hasClickAction()

    private fun left(tag: String) = composeRule.onNodeWithTag(tag).getBoundsInRoot().left
    private fun top(tag: String) = composeRule.onNodeWithTag(tag).getBoundsInRoot().top

    @Test
    fun aHomeCardOpensAnAlbumWithItsHeaderAndTwoDiscsThenBackToHome() {
        launch()
        waitForHome()
        waitForTag(recent("al-3"))

        composeRule.onNodeWithTag(recent("al-3")).performClick()

        waitForAlbumPage("Les Heures Bleues")
        waitForText("Mira Vale")
        waitForText(text(DesignR.string.maigo_disc, 1))
        waitForText(text(DesignR.string.maigo_disc, 2))
        waitForText("Minuit Doux")
        waitForText("Aube Pâle")
        waitFor(hasText("2025, ${plural(LibraryR.plurals.library_tracks, 4)}", substring = true))
        waitForSelectedTab(R.string.tab_home)

        back()
        waitForHome()
        waitUntilGone(hasTestTag(DetailTags.LIST))
    }

    @Test
    fun aTrackOfTwoArtistsOpensItsAlbumThenAnArtistThenBackToTheHome() {
        launch()
        waitForHome()

        composeRule.onNodeWithTag(tile("tr-8")).longPress()
        waitFor(entry(text(DesignR.string.maigo_go_to_album)))
        waitFor(entry("Mira Vale"))
        waitFor(entry("Nova Reyes"))
        composeRule.onNode(entry(text(DesignR.string.maigo_go_to_album))).performClick()

        waitForAlbumPage("Deux Voix")
        waitUntilGone(entry(text(DesignR.string.maigo_go_to_album)))
        waitForText("Marée Haute")
        composeRule.onNode(moreOf("Marée Haute")).performClick()
        waitFor(entry("Mira Vale"))
        waitFor(entry("Nova Reyes"))
        composeRule.onNode(entry("Nova Reyes")).performClick()

        waitFor(hasText("Nova Reyes") and !hasClickAction())
        waitUntilGone(entry("Nova Reyes"))
        waitForTag(DetailTags.LIST)
        waitFor(hasText(plural(LibraryR.plurals.library_albums, FakeCatalog().albumsOf("ar-3").size)))

        back()
        waitForAlbumPage("Deux Voix")
        back()
        waitForHome()
    }

    @Test
    fun eachTabKeepsItsStackAndATapOnTheCurrentTabGoesBackToItsRoot() {
        launch()
        waitForHome()
        waitForTag(recent("al-3"))
        composeRule.onNodeWithTag(recent("al-3")).performClick()
        waitForAlbumPage("Les Heures Bleues")

        openTab(R.string.tab_library)
        waitForSelectedTab(R.string.tab_library)
        waitForTag(LibraryTags.LIST)
        waitUntilGone(hasTestTag(DetailTags.LIST))

        openTab(R.string.tab_home)
        waitForSelectedTab(R.string.tab_home)
        waitForAlbumPage("Les Heures Bleues")

        openTab(R.string.tab_home)
        waitForHome()
        waitUntilGone(hasTestTag(DetailTags.LIST))
    }

    @Test
    fun theGearOpensTheSettingsUnderTheBarAndBackComesHome() {
        launch()
        waitForHome()

        composeRule.onNode(hasContentDescription(text(HomeR.string.home_settings))).performClick()

        waitForTag(SettingsTags.LIST)
        composeRule.onNodeWithTag(party.maigo.music.navigation.ShellTags.BOTTOM_BAR).assertIsDisplayed()
        waitForSelectedTab(R.string.tab_home)

        back()
        waitForHome()
    }

    @Test
    fun theFavoritesTileOpensTheFavoritesTab() {
        launch()
        waitForHome()

        composeRule.onNodeWithTag(TILE_FAVORITES).performClick()

        waitForSelectedTab(R.string.tab_favorites)
        waitFor(hasTestTag(FavoritesTags.LIST) or hasTestTag(FavoritesTags.EMPTY_STATE))
        waitForText(text(FavoritesR.string.favorites_title))
    }

    @Test
    fun aGenreSeeAllOpensTheLibraryFilteredOnThatGenre() {
        launch()
        waitForHome()
        val seeAll = hasText(text(HomeR.string.home_see_all))
        scrollTo(homeList, seeAll)

        composeRule.onAllNodes(seeAll).onFirst().performClick()

        waitForSelectedTab(R.string.tab_library)
        waitForTag(LibraryTags.LIST)
        // The genre holds the albums 001, 004… (index 1 of 3), sorted A-Z: 003 belongs to another genre.
        waitForText("Album 001")
        assertTrue(!exists(hasText("Album 003")))
        assertTrue(fake.calls("getAlbumList2").any { it.params["genre"] == listOf("Chamber Pop") })
    }

    @Test
    fun aDecadeCardOpensTheLibraryFilteredOnThatDecade() {
        launch()
        waitForHome()
        scrollTo(homeList, hasTestTag(decade(2000)))

        composeRule.onNodeWithTag(decade(2000)).performClick()

        waitForSelectedTab(R.string.tab_library)
        waitForTag(LibraryTags.LIST)
        // 2000 to 2009: 001 (2001) is in, 010 (2010) and the hand-made albums are out.
        waitForText("Album 001")
        assertTrue(!exists(hasText("Album 010")))
        assertTrue(!exists(hasText("First Light")))
    }

    @Test
    fun theQuickPicksPutTheTracksAlreadyPlayedFirstAndALongPressOpensTheMenu() {
        launch()
        waitForHome()
        val order = listOf(TILE_FAVORITES, tile("tr-4"), tile("tr-8"), tile("tr-1"), tile("tr-6"))
        order.forEach { waitForTag(it) }

        val positions = order.map { top(it) to left(it) }
        assertEquals(positions.sortedWith(compareBy({ it.first.value }, { it.second.value })), positions)

        composeRule.onNodeWithTag(tile("tr-4")).longPress()
        waitFor(entry(text(DesignR.string.maigo_favorite_add)))
        waitFor(entry(text(DesignR.string.maigo_go_to_album)))
        waitFor(entry(text(DesignR.string.maigo_go_to_artist)))
        closeSheet()
        waitUntilGone(entry(text(DesignR.string.maigo_favorite_add)))
        waitForHome()
    }

    @Test
    fun aNewAccountShowsEightTracksAndNoFavoritesTile() {
        fake.freshAccount = true
        launch()
        waitFor(tagStartsWith(TILE_TRACK_PREFIX))

        composeRule.waitUntil(TIMEOUT_MILLIS) {
            composeRule.onAllNodes(tagStartsWith(TILE_TRACK_PREFIX)).fetchSemanticsNodes().size == QUICK_PICKS
        }
        assertTrue(!exists(hasTestTag(TILE_FAVORITES)))
    }

    private companion object {
        const val QUICK_PICKS = 8
    }
}
