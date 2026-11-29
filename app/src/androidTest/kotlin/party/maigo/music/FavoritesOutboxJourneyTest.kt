package party.maigo.music

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import party.maigo.music.core.designsystem.R as DesignR
import party.maigo.music.feature.favorites.FavoritesTags

/**
 * Journeys of the favorites against the fake server: a heart sent at once online, a favorite kept offline with its
 * clock then sent when the network returns, a removal put back before any send (no call), and a refusal of the
 * server that puts the heart back. The fake server holds no favorite unless a journey stars one before [launch].
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
@OptIn(ExperimentalTestApi::class)
class FavoritesOutboxJourneyTest : AppJourneyTest() {
    private val star = "star"
    private val unstar = "unstar"

    private fun waitForHome() = waitForTag(FakeOpenSubsonicServer.TRACK_TILE_TAG)

    private fun option(label: String) = hasText(label) and hasClickAction()

    private fun description(id: Int) = hasContentDescription(text(id))

    /** The heart of the action row of a page: the only heart that can be clicked. */
    private fun heart(id: Int) = description(id) and hasClickAction()

    private val pendingHeart = hasContentDescription(text(DesignR.string.maigo_favorite_pending))
    private val favoriteHeart = hasContentDescription(text(DesignR.string.maigo_favorite))

    /** The « … » button of the track row showing [title]. */
    private fun moreOf(title: String) = hasContentDescription(text(DesignR.string.maigo_more_actions)) and
        hasAnyAncestor(hasTestTag(TRACK_ROW) and hasAnyDescendant(hasText(title)))

    /** Adds [title] to the favorites from its menu on the open album page, then closes the menu. */
    private fun favoriteFromItsMenu(title: String) {
        composeRule.onNode(moreOf(title)).performClick()
        waitFor(option(text(DesignR.string.maigo_favorite_add)))
        composeRule.onNode(option(text(DesignR.string.maigo_favorite_add))).performClick()
        waitFor(option(text(DesignR.string.maigo_favorite_remove)))
        closeSheet()
        waitUntilGone(option(text(DesignR.string.maigo_favorite_remove)))
    }

    private fun openFavorites() {
        openTab(R.string.tab_favorites)
        waitForSelectedTab(R.string.tab_favorites)
    }

    private fun waitForStarCalls(count: Int) = waitUntilTrue { fake.callsTo(star) >= count }

    @Test
    fun aHeartOnAnAlbumIsSentToTheServerAtOnce() {
        launch()
        waitForHome()
        openAlbum("al-3", "Les Heures Bleues")
        waitFor(heart(DesignR.string.maigo_favorite_add))
        fake.resetCalls()

        composeRule.onNode(heart(DesignR.string.maigo_favorite_add)).performClick()

        waitForStarCalls(1)
        assertEquals("al-3", fake.calls(star).single().albumId)
        // The heart is the plain favorite again once the line is settled: no clock.
        waitFor(heart(DesignR.string.maigo_favorite_remove))
        assertTrue(!existsUnmerged(ACTION_BADGE))
        assertTrue(fake.isAlbumStarred("al-3"))
    }

    @Test
    fun aFavoriteMadeOfflineShowsItsClockOnTheTabThenIsSentWhenTheNetworkReturns() {
        launch()
        waitForHome()
        // The tab loads once while online: its page is in the cache and the offline tab shows the rows.
        openFavorites()
        waitForTag(FavoritesTags.EMPTY_STATE)
        openTab(R.string.tab_home)
        openAlbum("al-3", "Les Heures Bleues")
        connectivity.setOnline(false)
        fake.resetCalls()

        favoriteFromItsMenu("Minuit Doux")

        waitFor(pendingHeart)
        waitForUnmerged(TRACK_BADGE)
        openFavorites()
        waitForTag(FavoritesTags.LIST)
        waitForText("Minuit Doux")
        waitForUnmerged(TRACK_BADGE)
        assertEquals(0, fake.callsTo(star))
        assertEquals(1, count("outbox"))

        connectivity.setOnline(true)

        waitForStarCalls(1)
        assertEquals("tr-4", fake.calls(star).single().id)
        waitUntilGoneUnmerged(TRACK_BADGE)
        waitForText("Minuit Doux")
        waitUntilTrue { count("outbox") == 0 }
        assertTrue(fake.isSongStarred("tr-4"))
    }

    @Test
    fun aRemovalMadeOfflineThenUndoneSendsNothing() {
        fake.starSong("tr-4")
        launch()
        waitForHome()
        // The album page is cached while online: its tab keeps it and shows it again offline.
        openAlbum("al-3", "Les Heures Bleues")
        openFavorites()
        waitForText("Minuit Doux")
        connectivity.setOnline(false)
        fake.resetCalls()

        composeRule.onNode(moreOf("Minuit Doux")).performClick()
        waitFor(option(text(DesignR.string.maigo_favorite_remove)))
        composeRule.onNode(option(text(DesignR.string.maigo_favorite_remove))).performClick()
        waitFor(option(text(DesignR.string.maigo_favorite_add)))
        closeSheet()
        waitUntilGone(option(text(DesignR.string.maigo_favorite_add)))
        // A pending removal is gone from the tab at once.
        waitUntilGone(hasText("Minuit Doux"))
        waitUntilTrue { count("outbox") == 1 }

        // The favorite put back from the album page: the line wants the state the server has, it is dropped.
        openTab(R.string.tab_home)
        waitForText("Les Heures Bleues")
        favoriteFromItsMenu("Minuit Doux")
        waitUntilTrue { count("outbox") == 0 }
        waitUntilGoneUnmerged(TRACK_BADGE)
        // Another favorite, made after it, is the proof: the lines leave in the order they were made.
        favoriteFromItsMenu("Fil de Soie")
        connectivity.setOnline(true)

        waitForStarCalls(1)
        assertEquals(listOf("tr-5"), fake.calls(star).map { it.id })
        assertEquals(0, fake.callsTo(unstar))
        waitUntilTrue { count("outbox") == 0 }
        assertTrue(fake.isSongStarred("tr-4"))
    }

    @Test
    fun aRefusalOfTheServerPutsTheHeartBackToItsPreviousState() {
        launch()
        waitForHome()
        openAlbum("al-3", "Les Heures Bleues")
        connectivity.setOnline(false)
        favoriteFromItsMenu("Minuit Doux")
        waitFor(pendingHeart)
        fake.errorFor["/rest/star.view"] = CODE_NOT_FOUND
        fake.resetCalls()

        connectivity.setOnline(true)

        waitForStarCalls(1)
        waitUntilGone(pendingHeart)
        waitUntilTrue { count("outbox") == 0 }
        assertTrue(!exists(favoriteHeart))
        assertTrue(!existsUnmerged(TRACK_BADGE))
        assertTrue(!fake.isSongStarred("tr-4"))
    }

    private companion object {
        const val CODE_NOT_FOUND = 70
    }
}
