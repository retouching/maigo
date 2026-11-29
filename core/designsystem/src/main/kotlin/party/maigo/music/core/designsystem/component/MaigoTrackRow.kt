package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

private const val TABULAR_DIGITS = "tnum"
internal const val TRACK_ROW_TAG = "track-row"
internal const val TRACK_ROW_CONTENT_TAG = "track-row-content"
internal const val TRACK_BADGE_TAG = "track-heart-badge"

/**
 * Track line of the album, playlist and favorites pages (validated mockups 2.2 and 4.1), 52dp high at least. The
 * leading slot is the track [number] (20dp, 13sp `textSecondary`, tabular digits) or, when [number] is null, a 40dp
 * [leadingCover]. Then the title (14sp `text`) with the optional [artists] (12sp `textSecondary`, hidden when
 * null: an album by one artist), a small heart (14dp, `primary`, or gray with a clock while pending), the
 * [durationText] (12sp, tabular digits) and a « … » button (18dp icon in a 48dp touch area, [onMoreClick]).
 * Place it full width, without the screen padding: the row adds the 18dp start margin and a 2dp end padding, so the
 * « … » icon centre sits 8dp inside the 18dp screen margin (26dp from the screen edge). Everything but « … » is one
 * merged accessibility node. The line is clickable only when [onClick] is given (inert for now: playback comes
 * later); without it there is no click action and no ripple. A long press calls [onLongClick] (the « … » menu),
 * announced as an action named [onLongClickLabel]; it adds no click action to a row without [onClick].
 */
@Composable
fun MaigoTrackRow(
    title: String,
    artists: String?,
    durationText: String,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    number: Int? = null,
    leadingCover: (@Composable () -> Unit)? = null,
    favoriteState: MaigoFavoriteState = MaigoFavoriteState.None,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val typography = MaigoTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    // The 48dp « … » button is part of the row; its icon centre sits trackMoreEndCenter inside the screen margin.
    val moreEndPadding = sizes.screenHorizontalPadding + sizes.trackMoreEndCenter - sizes.touchTarget / 2
    val numberStyle = remember(typography) {
        typography.bodyMedium.copy(fontFeatureSettings = TABULAR_DIGITS, textAlign = TextAlign.Center)
    }
    val durationStyle = remember(typography) { typography.bodySmall.copy(fontFeatureSettings = TABULAR_DIGITS) }
    val favoriteLabel = when (favoriteState) {
        MaigoFavoriteState.None -> null
        MaigoFavoriteState.Favorite -> stringResource(R.string.maigo_favorite)
        MaigoFavoriteState.Pending -> stringResource(R.string.maigo_favorite_pending)
    }
    Row(
        modifier = modifier
            .heightIn(min = sizes.trackMinHeight)
            .padding(start = sizes.screenHorizontalPadding, end = moreEndPadding)
            .testTag(TRACK_ROW_TAG),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = sizes.trackMinHeight)
                .testTag(TRACK_ROW_CONTENT_TAG)
                .maigoFocusRing(interactionSource, MaigoTheme.shapes.tile)
                .then(
                    when {
                        onClick != null -> Modifier.combinedClickable(
                            interactionSource = interactionSource,
                            indication = ripple(),
                            role = Role.Button,
                            onLongClickLabel = onLongClickLabel,
                            onLongClick = onLongClick,
                            onClick = onClick
                        )
                        onLongClick != null -> Modifier.longPressOnly(onLongClick, onLongClickLabel)
                        else -> Modifier.semantics(mergeDescendants = true) {}
                    }
                ),
            horizontalArrangement = Arrangement.spacedBy(sizes.trackGap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (number != null) {
                Text(
                    text = remember(number) { number.toString() },
                    style = numberStyle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    modifier = Modifier.width(sizes.trackNumberWidth)
                )
            } else if (leadingCover != null) {
                Box(Modifier.size(sizes.trackCover)) { leadingCover() }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = typography.bodyLarge,
                    color = colors.text,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fixedLineHeight(typography.bodyLarge)
                )
                if (artists != null) {
                    Text(
                        text = artists,
                        style = typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fixedLineHeight(typography.bodySmall)
                    )
                }
            }
            if (favoriteLabel != null) {
                SmallHeart(favoriteState, favoriteLabel)
            }
            Text(
                text = durationText,
                style = durationStyle,
                color = colors.textSecondary,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(sizes.trackGap - sizes.trackMoreOverlap))
        MaigoMoreButton(onMoreClick)
    }
}

/** A long press with no tap: the row keeps no click action (a tap on a track does nothing until playback). */
private fun Modifier.longPressOnly(onLongClick: () -> Unit, label: String?): Modifier = this
    .pointerInput(onLongClick) { detectTapGestures(onLongPress = { onLongClick() }) }
    .semantics(mergeDescendants = true) {
        onLongClick(label = label) {
            onLongClick()
            true
        }
    }

@Composable
private fun SmallHeart(state: MaigoFavoriteState, label: String) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    Box(Modifier.size(sizes.trackHeart)) {
        Icon(
            imageVector = MaigoIcons.HeartFilled,
            contentDescription = label,
            modifier = Modifier.size(sizes.trackHeart),
            tint = if (state == MaigoFavoriteState.Favorite) colors.primary else colors.textSecondary
        )
        if (state == MaigoFavoriteState.Pending) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = sizes.trackHeartBadgeEnd, y = sizes.trackHeartBadgeBottom)
                    .size(sizes.trackHeartBadge)
                    .clip(CircleShape)
                    .background(colors.background)
                    .testTag(TRACK_BADGE_TAG),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaigoIcons.Clock,
                    contentDescription = null,
                    modifier = Modifier.size(sizes.trackHeartBadgeIcon),
                    tint = colors.textSecondary
                )
            }
        }
    }
}

@Composable
internal fun MaigoMoreButton(onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(sizes.touchTarget)
            .clip(CircleShape)
            .maigoFocusRing(interactionSource, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = MaigoIcons.MoreHorizontal,
            contentDescription = stringResource(R.string.maigo_more_actions),
            modifier = Modifier.size(sizes.trackMoreIcon),
            tint = MaigoTheme.colors.textSecondary
        )
    }
}
