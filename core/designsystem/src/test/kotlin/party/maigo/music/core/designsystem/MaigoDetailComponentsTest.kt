package party.maigo.music.core.designsystem

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import party.maigo.music.core.designsystem.component.ACTION_BADGE_TAG
import party.maigo.music.core.designsystem.component.DETAIL_ART_TAG
import party.maigo.music.core.designsystem.component.MaigoActionRow
import party.maigo.music.core.designsystem.component.MaigoDetailArt
import party.maigo.music.core.designsystem.component.MaigoDetailCoverItem
import party.maigo.music.core.designsystem.component.MaigoDetailHeader
import party.maigo.music.core.designsystem.component.MaigoDetailSkeleton
import party.maigo.music.core.designsystem.component.MaigoDetailSkeletonKind
import party.maigo.music.core.designsystem.component.MaigoDiscHeader
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.component.MaigoListFooter
import party.maigo.music.core.designsystem.component.MaigoTrackRow
import party.maigo.music.core.designsystem.component.TRACK_BADGE_TAG
import party.maigo.music.core.designsystem.component.TRACK_ROW_CONTENT_TAG
import party.maigo.music.core.designsystem.component.TRACK_ROW_TAG
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaigoDetailComponentsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private fun centerY(description: String): Float {
        val bounds = composeRule.onNodeWithContentDescription(description).getUnclippedBoundsInRoot()
        return (bounds.top + bounds.bottom).value / 2f
    }

    @Test
    fun heartDescribesEachState() {
        val state = androidx.compose.runtime.mutableStateOf(MaigoFavoriteState.None)
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoActionRow(
                    favoriteState = state.value,
                    onFavoriteClick = { clicks++ },
                    onMoreClick = {},
                    onShuffleClick = {},
                    onPlayClick = {}
                )
            }
        }
        composeRule.onNodeWithContentDescription("Add to favorites").assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, clicks)
        state.value = MaigoFavoriteState.Favorite
        composeRule.onNodeWithContentDescription("Remove from favorites").assertIsDisplayed().performClick()
        state.value = MaigoFavoriteState.Pending
        composeRule.onNodeWithContentDescription("Favorite waiting to be sent").assertIsDisplayed().performClick()
        assertEquals(3, clicks)
    }

    @Test
    fun downloadIsDisabledAnnouncedAndInert() {
        var downloads = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoActionRow(
                    favoriteState = MaigoFavoriteState.None,
                    onDownloadClick = { downloads++ },
                    onMoreClick = {},
                    onShuffleClick = {},
                    onPlayClick = {}
                )
            }
        }
        val download = composeRule.onNodeWithContentDescription("Download")
        download.assertIsNotEnabled().performClick()
        assertEquals(0, downloads)
        assertEquals(
            true,
            download.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Disabled) != null
        )
    }

    @Test
    fun allIconsAre24dpAndCenteredOnThePlayButtonAxis() {
        composeRule.setContent {
            MaigoTheme {
                MaigoActionRow(
                    favoriteState = MaigoFavoriteState.Favorite,
                    onMoreClick = {},
                    onShuffleClick = {},
                    onPlayClick = {}
                )
            }
        }
        val playBox = composeRule.onNodeWithContentDescription("Play").getUnclippedBoundsInRoot()
        val axis = (playBox.top + playBox.bottom).value / 2f
        composeRule.onNodeWithContentDescription("Play").assertTouchWidthIsEqualTo(48.dp)
        listOf("Remove from favorites", "Download", "More actions", "Shuffle", "Play").forEach {
            val box = composeRule.onNodeWithContentDescription(it).getUnclippedBoundsInRoot()
            val icon = composeRule.onNodeWithContentDescription(it, useUnmergedTree = true)
                .assertWidthIsEqualTo(24.dp).assertHeightIsEqualTo(24.dp).getUnclippedBoundsInRoot()
            assertEquals(it, axis, (icon.top + icon.bottom).value / 2f, 0.5f)
            val boxCenterX = (box.left + box.right).value / 2f
            // The play triangle is nudged 1dp to the right on purpose.
            val nudge = if (it == "Play") 1f else 0f
            assertEquals(it, boxCenterX + nudge, (icon.left + icon.right).value / 2f, 0.5f)
        }
    }

    @Test
    fun pendingHeartShowsTheClockBadgeOnlyWhilePending() {
        val state = androidx.compose.runtime.mutableStateOf(MaigoFavoriteState.Favorite)
        composeRule.setContent {
            MaigoTheme {
                MaigoActionRow(favoriteState = state.value, onShuffleClick = {}, onPlayClick = {})
            }
        }
        composeRule.onNodeWithTag(ACTION_BADGE_TAG, useUnmergedTree = true).assertDoesNotExist()
        state.value = MaigoFavoriteState.Pending
        composeRule.onNodeWithTag(ACTION_BADGE_TAG, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun optionalHeartAndMoreAreHiddenAndFavoritesShowTheMeta() {
        composeRule.setContent {
            MaigoTheme {
                MaigoActionRow(meta = "6 tracks, 24 min", onShuffleClick = {}, onPlayClick = {})
            }
        }
        composeRule.onNodeWithContentDescription("Add to favorites", useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithContentDescription("More actions").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("Download").assertIsDisplayed()
        composeRule.onNodeWithText("6 tracks, 24 min").assertIsDisplayed()
    }

    @Test
    fun disabledPlayAndShuffleDoNothing() {
        var played = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoActionRow(
                    playEnabled = false,
                    onShuffleClick = { played++ },
                    onPlayClick = { played++ }
                )
            }
        }
        composeRule.onNodeWithContentDescription("Play").assertIsNotEnabled().performClick()
        composeRule.onNodeWithContentDescription("Shuffle").assertIsNotEnabled().performClick()
        assertEquals(0, played)
    }

    @Test
    fun enabledPlayAndShuffleClick() {
        var played = 0
        composeRule.setContent {
            MaigoTheme { MaigoActionRow(onShuffleClick = { played += 1 }, onPlayClick = { played += 10 }) }
        }
        composeRule.onNodeWithContentDescription("Play").assertIsEnabled().performClick()
        composeRule.onNodeWithContentDescription("Shuffle").performClick()
        assertEquals(11, played)
    }

    @Test
    fun trackRowShowsNumberTitleArtistsDurationAndMore() {
        var more = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoTrackRow(
                    title = "Slow Tide",
                    artists = "Mira Voss",
                    durationText = "3:21",
                    number = 4,
                    onMoreClick = { more++ }
                )
            }
        }
        composeRule.onNodeWithText("4").assertIsDisplayed()
        composeRule.onNodeWithText("Slow Tide").assertIsDisplayed()
        composeRule.onNodeWithText("Mira Voss").assertIsDisplayed()
        composeRule.onNodeWithText("3:21").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("More actions").assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(1, more)
        composeRule.onNodeWithTag(TRACK_ROW_TAG).assertHeightIsAtLeast(52.dp)
    }

    @Test
    fun trackRowHidesArtistsAndIsInertWithoutOnClick() {
        composeRule.setContent {
            MaigoTheme {
                MaigoTrackRow(title = "Slow Tide", artists = null, durationText = "3:21", number = 1, onMoreClick = {})
            }
        }
        composeRule.onNodeWithText("Mira Voss").assertDoesNotExist()
        composeRule.onNodeWithTag(TRACK_ROW_CONTENT_TAG).assertHasNoClickAction()
    }

    @Test
    fun trackRowIsClickableWithOnClick() {
        var clicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoTrackRow(
                    title = "Slow Tide",
                    artists = null,
                    durationText = "3:21",
                    number = 1,
                    onMoreClick = {},
                    onClick = { clicks++ }
                )
            }
        }
        composeRule.onNodeWithTag(TRACK_ROW_CONTENT_TAG).assertHasClickAction().performClick()
        assertEquals(1, clicks)
    }

    @Test
    fun trackRowHeartStatesAreAnnouncedExactly() {
        val state = androidx.compose.runtime.mutableStateOf(MaigoFavoriteState.Favorite)
        composeRule.setContent {
            MaigoTheme {
                MaigoTrackRow(
                    title = "Slow Tide",
                    artists = null,
                    durationText = "3:21",
                    number = 1,
                    favoriteState = state.value,
                    onMoreClick = {}
                )
            }
        }
        fun heart(description: String) = composeRule.onNodeWithContentDescription(description, useUnmergedTree = true)
        heart("Favorite").assertIsDisplayed()
        heart("Favorite waiting to be sent").assertDoesNotExist()
        composeRule.onNodeWithTag(TRACK_BADGE_TAG, useUnmergedTree = true).assertDoesNotExist()
        state.value = MaigoFavoriteState.Pending
        heart("Favorite waiting to be sent").assertIsDisplayed()
        heart("Favorite").assertDoesNotExist()
        composeRule.onNodeWithTag(TRACK_BADGE_TAG, useUnmergedTree = true).assertIsDisplayed()
        state.value = MaigoFavoriteState.None
        heart("Favorite").assertDoesNotExist()
        heart("Favorite waiting to be sent").assertDoesNotExist()
        composeRule.onNodeWithTag(TRACK_BADGE_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun trackRowMoreButtonReactsAtBothEdgesOf48dp() {
        var more = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoTrackRow(title = "Slow Tide", artists = null, durationText = "3:21", number = 1, onMoreClick = {
                    more++
                })
            }
        }
        val node = composeRule.onNodeWithContentDescription("More actions").assertWidthIsEqualTo(48.dp)
        node.performTouchInput { click(Offset(2f, centerY)) }
        node.performTouchInput { click(Offset(width - 2f, centerY)) }
        assertEquals(2, more)
        val row = composeRule.onNodeWithTag(TRACK_ROW_TAG).getUnclippedBoundsInRoot()
        val button = node.getUnclippedBoundsInRoot()
        assertEquals("button ends with the row", row.right.value, button.right.value, 0.5f)
    }

    @Test
    fun trackRowCoverReplacesTheNumber() {
        composeRule.setContent {
            MaigoTheme {
                MaigoTrackRow(
                    title = "Slow Tide",
                    artists = "Mira Voss",
                    durationText = "3:21",
                    onMoreClick = {},
                    leadingCover = {
                        androidx.compose.foundation.layout.Box(
                            androidx.compose.ui.Modifier.testTag("lead-cover").fillMaxSize()
                        )
                    }
                )
            }
        }
        composeRule.onNodeWithTag(
            "lead-cover",
            useUnmergedTree = true
        ).assertWidthIsEqualTo(40.dp).assertHeightIsEqualTo(40.dp)
    }

    @Test
    fun discHeaderIsAHeadingWithTheNumber() {
        composeRule.setContent { MaigoTheme { MaigoDiscHeader(number = 2) } }
        val node = composeRule.onNodeWithText("Disc 2")
        node.assertIsDisplayed()
        assertTrue(node.fetchSemanticsNode().config.contains(SemanticsProperties.Heading))
    }

    @Test
    fun discHeaderIsSpaced24dpAboveAnd4dpBelow() {
        composeRule.setContent {
            MaigoTheme {
                androidx.compose.foundation.layout.Column {
                    androidx.compose.foundation.layout.Box(
                        Modifier.testTag("before").fillMaxWidth().height(52.dp)
                    )
                    MaigoDiscHeader(number = 2, modifier = Modifier.testTag("disc"))
                    androidx.compose.foundation.layout.Box(Modifier.testTag("after").fillMaxWidth().height(52.dp))
                }
            }
        }
        val before = composeRule.onNodeWithTag("before").getUnclippedBoundsInRoot()
        val disc = composeRule.onNodeWithTag("disc").getUnclippedBoundsInRoot()
        val after = composeRule.onNodeWithTag("after").getUnclippedBoundsInRoot()
        assertEquals(24f, (disc.top - before.bottom).value, 0.5f)
        assertEquals(4f, (after.top - disc.bottom).value, 0.5f)
    }

    private fun art(id: String) = MaigoDetailCoverItem(null, coverPlaceholderFor(id))

    @Test
    fun albumHeaderHas200dpCoverAndClickableArtist() {
        var artistClicks = 0
        composeRule.setContent {
            MaigoTheme {
                MaigoDetailHeader(
                    title = "Night Shift",
                    art = MaigoDetailArt.Album(art("a")),
                    subtitle = "Mira Voss",
                    onSubtitleClick = { artistClicks++ },
                    meta = "2024, 12 tracks, 52 min"
                )
            }
        }
        composeRule.onNodeWithTag(DETAIL_ART_TAG).assertWidthIsEqualTo(200.dp).assertHeightIsEqualTo(200.dp)
        composeRule.onNodeWithText("Night Shift").assertIsDisplayed()
        composeRule.onNodeWithText("2024, 12 tracks, 52 min").assertIsDisplayed()
        val link = composeRule.onNodeWithText("Mira Voss").assertHasClickAction().assertTouchHeightIsEqualTo(48.dp)
        link.performClick()
        assertEquals(1, artistClicks)
        // The 48dp touch area does not grow the layout: the link keeps its text line and the 4dp gaps.
        val linkBounds = link.getUnclippedBoundsInRoot()
        assertTrue("link line is $linkBounds", (linkBounds.bottom - linkBounds.top).value < 30f)
        val titleBounds = composeRule.onNodeWithText("Night Shift").getUnclippedBoundsInRoot()
        assertEquals(4f, (linkBounds.top - titleBounds.bottom).value, 0.5f)
        val metaBounds = composeRule.onNodeWithText("2024, 12 tracks, 52 min").getUnclippedBoundsInRoot()
        assertEquals(4f, (metaBounds.top - linkBounds.bottom).value, 0.5f)
    }

    @Test
    fun artistHeaderIsRound160dpAndPlaylistMosaic176dpWithTextOwner() {
        val kind = mutableIntStateOf(0)
        composeRule.setContent {
            MaigoTheme {
                if (kind.intValue == 0) {
                    MaigoDetailHeader(title = "Mira Voss", art = MaigoDetailArt.Artist(art("x")), meta = "3 albums")
                } else {
                    MaigoDetailHeader(
                        title = "Road mix",
                        art = MaigoDetailArt.Playlist(
                            persistentListOf(art("1"), art("2")),
                            coverPlaceholderFor("p")
                        ),
                        subtitle = "alice",
                        meta = "12 tracks"
                    )
                }
            }
        }
        composeRule.onNodeWithTag(DETAIL_ART_TAG).assertWidthIsEqualTo(160.dp).assertHeightIsEqualTo(160.dp)
        kind.intValue = 1
        composeRule.onNodeWithTag(DETAIL_ART_TAG).assertWidthIsEqualTo(176.dp).assertHeightIsEqualTo(176.dp)
        composeRule.onNodeWithText("alice").assertHasNoClickAction()
    }

    @Test
    fun playlistCoverOfTheServerIsOneSquare176dpImage() {
        composeRule.setContent {
            MaigoTheme {
                MaigoDetailHeader(
                    title = "Road mix",
                    art = MaigoDetailArt.PlaylistCover(art("x")),
                    subtitle = "bruno",
                    meta = "12 tracks"
                )
            }
        }
        composeRule.onNodeWithTag(DETAIL_ART_TAG).assertWidthIsEqualTo(176.dp).assertHeightIsEqualTo(176.dp)
        composeRule.onNodeWithText("bruno").assertHasNoClickAction()
    }

    @Test
    fun footerShowsItsText() {
        composeRule.setContent { MaigoTheme { MaigoListFooter("12 tracks, 52 min") } }
        composeRule.onNodeWithText("12 tracks, 52 min").assertIsDisplayed()
    }

    @Test
    fun skeletonImitatesEachHeaderShape() {
        val kind = androidx.compose.runtime.mutableStateOf(MaigoDetailSkeletonKind.Album)
        composeRule.setContent { MaigoTheme { MaigoDetailSkeleton(kind.value) } }
        composeRule.onNodeWithContentDescription("Loading").assertIsDisplayed()
        composeRule.onNodeWithTag(DETAIL_ART_TAG).assertWidthIsEqualTo(200.dp).assertHeightIsEqualTo(200.dp)
        kind.value = MaigoDetailSkeletonKind.Artist
        composeRule.onNodeWithTag(DETAIL_ART_TAG).assertWidthIsEqualTo(160.dp).assertHeightIsEqualTo(160.dp)
        kind.value = MaigoDetailSkeletonKind.Playlist
        composeRule.onNodeWithTag(DETAIL_ART_TAG).assertWidthIsEqualTo(176.dp).assertHeightIsEqualTo(176.dp)
    }
}
