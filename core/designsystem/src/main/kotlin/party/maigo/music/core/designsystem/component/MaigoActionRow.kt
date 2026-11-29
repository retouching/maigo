package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val ACTION_BADGE_TAG = "action-heart-badge"

/**
 * Action row of the detail pages (validated mockup 2.2, v2 feedback): on the left a heart ([favoriteState], hidden
 * when null), a download and a « … » ([onMoreClick], hidden when null); on the right shuffle (icon only) and play as
 * a filled 48dp circle. Every icon is 24dp in a 48dp button without background, all centered on the same axis as the
 * play circle. The download is disabled until downloads exist (`downloadEnabled`). [meta] (12sp `textSecondary`) is
 * the favorites variant: it follows the download button, with no heart and no « … ». Disabled play and shuffle
 * (`playEnabled` false) drop to `placeholder` icons and a `surfaceHigh` circle, and are announced as disabled.
 *
 * It has no vertical margin: the caller puts 14dp above and 6dp below (mockup `.acts`). Place it full width,
 * without the screen's horizontal padding: the row adds the 18dp margin itself, minus the 12dp
 * each 24dp icon already has inside its 48dp button, so the icons line up with the page text.
 */
@Composable
fun MaigoActionRow(
    onShuffleClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
    favoriteState: MaigoFavoriteState? = null,
    onFavoriteClick: () -> Unit = {},
    downloadEnabled: Boolean = false,
    onDownloadClick: () -> Unit = {},
    onMoreClick: (() -> Unit)? = null,
    meta: String? = null,
    playEnabled: Boolean = true
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val iconInset = (sizes.touchTarget - sizes.actionIcon) / 2
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = sizes.screenHorizontalPadding - iconInset, end = sizes.screenHorizontalPadding),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (favoriteState != null) {
            HeartButton(favoriteState, onFavoriteClick)
        }
        ActionIconButton(
            icon = MaigoIcons.Download,
            description = stringResource(R.string.maigo_download),
            tint = colors.textSecondary,
            enabled = downloadEnabled,
            onClick = onDownloadClick
        )
        if (onMoreClick != null) {
            ActionIconButton(
                icon = MaigoIcons.MoreHorizontal,
                description = stringResource(R.string.maigo_more_actions),
                tint = colors.textSecondary,
                onClick = onMoreClick
            )
        }
        if (meta == null) {
            Spacer(Modifier.weight(1f))
        } else {
            Text(
                text = meta,
                style = MaigoTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = MaigoTheme.spacing.s4)
            )
        }
        ActionIconButton(
            icon = MaigoIcons.Shuffle,
            description = stringResource(R.string.maigo_shuffle),
            tint = colors.text,
            enabled = playEnabled,
            onClick = onShuffleClick
        )
        PlayButton(enabled = playEnabled, onClick = onPlayClick)
    }
}

@Composable
private fun HeartButton(state: MaigoFavoriteState, onClick: () -> Unit) {
    val colors = MaigoTheme.colors
    val icon = if (state == MaigoFavoriteState.None) MaigoIcons.Heart else MaigoIcons.HeartFilled
    val tint = when (state) {
        MaigoFavoriteState.None -> colors.text
        MaigoFavoriteState.Favorite -> colors.primary
        MaigoFavoriteState.Pending -> colors.textSecondary
    }
    val description = when (state) {
        MaigoFavoriteState.None -> stringResource(R.string.maigo_favorite_add)
        MaigoFavoriteState.Favorite -> stringResource(R.string.maigo_favorite_remove)
        MaigoFavoriteState.Pending -> stringResource(R.string.maigo_favorite_pending)
    }
    ActionIconButton(
        icon = icon,
        description = description,
        tint = tint,
        onClick = onClick,
        showClockBadge = state == MaigoFavoriteState.Pending
    )
}

/** A 24dp icon in a 48dp round button without background. Disabled: `placeholder` tint and announced disabled. */
@Composable
private fun ActionIconButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    onClick: () -> Unit,
    enabled: Boolean = true,
    showClockBadge: Boolean = false
) {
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
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = description,
            modifier = Modifier.size(sizes.actionIcon),
            tint = if (enabled) tint else MaigoTheme.colors.placeholder
        )
        if (showClockBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = sizes.actionBadgeEndInset, bottom = sizes.actionBadgeBottomInset)
                    .size(sizes.actionBadge)
                    .clip(CircleShape)
                    .background(MaigoTheme.colors.background)
                    .testTag(ACTION_BADGE_TAG),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = MaigoIcons.Clock,
                    contentDescription = null,
                    modifier = Modifier.size(sizes.actionBadgeIcon),
                    tint = MaigoTheme.colors.textSecondary
                )
            }
        }
    }
}

@Composable
private fun PlayButton(enabled: Boolean, onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(sizes.touchTarget)
            .clip(CircleShape)
            .background(if (enabled) colors.primary else colors.surfaceHigh)
            .maigoFocusRing(interactionSource, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = MaigoIcons.Play,
            contentDescription = stringResource(R.string.maigo_play),
            modifier = Modifier.padding(start = sizes.playIconNudge).size(sizes.actionIcon),
            tint = if (enabled) colors.onPrimary else colors.placeholder
        )
    }
}
