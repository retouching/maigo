package party.maigo.music.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.LocalAnimationsEnabled
import party.maigo.music.core.designsystem.theme.MaigoTheme

internal const val GROUP_HEADER_TAG = "settings-group-header"
internal const val GROUP_ICON_TAG = "group-icon"
internal const val SETTINGS_ROW_TAG = "settings-row"
internal const val SETTINGS_TRAILING_TAG = "settings-trailing"

private const val HIGHLIGHT_HOLD_MS = 1_000L
private const val HIGHLIGHT_FADE_MS = 400

/** What a [MaigoSettingsRow] shows at its end when it has no value. */
enum class MaigoSettingsTrailing { None, Chevron, External }

/**
 * Settings group title (validated mockup 9.x, class `.sgh`): a 14dp [icon] and the [label] (12sp 500
 * `textSecondary`), 6dp apart, 4dp in from the screen margin and 8dp above the group card. A heading.
 */
@Composable
fun MaigoSettingsGroupHeader(icon: ImageVector, label: String, modifier: Modifier = Modifier) {
    val sizes = MaigoTheme.sizes
    Row(
        modifier = modifier
            .testTag(GROUP_HEADER_TAG)
            .semantics(mergeDescendants = true) { heading() }
            .padding(start = sizes.groupStartPadding, bottom = sizes.groupBottomPadding),
        horizontalArrangement = Arrangement.spacedBy(sizes.groupGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(sizes.groupIcon).testTag(GROUP_ICON_TAG),
            tint = MaigoTheme.colors.textSecondary
        )
        BasicText(
            text = label,
            style = MaigoTheme.typography.groupLabel.copy(color = MaigoTheme.colors.textSecondary),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Card of settings rows (`.c22`): `surface`, 22dp radius, a 1dp `divider` between rows. */
@Composable
fun MaigoSettingsCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    MaigoDividedColumn(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaigoTheme.shapes.card)
            .background(MaigoTheme.colors.surface),
        content = content
    )
}

/**
 * Settings line (validated mockup 9.x, class `.srow`), to place in a [MaigoSettingsCard]: a 20dp [icon] in
 * `textSecondary`, the [label] (14sp 500) with an optional [supporting] line (12sp `textSecondary`), then either a
 * [value] (13sp `textSecondary`, or bold `text` when [valueStrong], like a total) or a [trailing] chevron or
 * external-link icon (18dp). 12dp by 18dp padding, 14dp between the parts, 44dp high at least. A non-null
 * [destructiveDescription] makes the row destructive: icon and label turn `error` and the text is announced as the
 * row's state (the caller passes it localized, so a destructive row can never go unannounced). Clickable, as a
 * button, only when [onClick] is given.
 *
 * [highlighted] lights the row `rowHighlight` for a second (a search result just reached), then fades it out over
 * 400ms; with animations removed it snaps off after the same second. Changing [highlightKey] (a counter from the
 * view model) restarts the highlight on a row that is already highlighted. [query] paints the matching parts of
 * the label and of the supporting line `primary` (also on a destructive row).
 */
@Composable
fun MaigoSettingsRow(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    supporting: String? = null,
    value: String? = null,
    valueStrong: Boolean = false,
    trailing: MaigoSettingsTrailing = MaigoSettingsTrailing.None,
    destructiveDescription: String? = null,
    highlighted: Boolean = false,
    highlightKey: Any? = null,
    query: String = "",
    onClick: (() -> Unit)? = null
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val destructive = destructiveDescription != null
    val highlight = rememberHighlight(highlighted, highlightKey)
    val interactionSource = remember { MutableInteractionSource() }
    val accent = if (destructive) colors.error else colors.text
    val iconTint = if (destructive) colors.error else colors.textSecondary
    val clickable = if (onClick != null) {
        Modifier.clickable(
            interactionSource = interactionSource,
            indication = ripple(),
            role = Role.Button,
            onClick = onClick
        )
    } else {
        Modifier
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = sizes.settingsRowMinHeight)
            .testTag(SETTINGS_ROW_TAG)
            .drawBehind { drawRect(highlight.value) }
            .then(clickable)
            .semantics(mergeDescendants = true) {
                if (destructiveDescription != null) stateDescription = destructiveDescription
            }
            .padding(horizontal = sizes.rowHorizontalPadding, vertical = sizes.rowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(sizes.settingsRowGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(sizes.rowIcon),
            tint = iconTint
        )
        Column(modifier = Modifier.weight(1f)) {
            MaigoHighlightedText(
                text = label,
                query = query,
                style = MaigoTheme.typography.listTitle,
                color = accent
            )
            if (supporting != null) {
                MaigoHighlightedText(
                    text = supporting,
                    query = query,
                    style = MaigoTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(top = sizes.accountLineTop)
                )
            }
        }
        if (value != null) {
            val valueStyle = MaigoTheme.typography.bodyMedium
            BasicText(
                text = value,
                style = if (valueStrong) {
                    valueStyle.copy(color = colors.text, fontWeight = FontWeight.Bold)
                } else {
                    valueStyle.copy(color = colors.textSecondary)
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else if (trailing != MaigoSettingsTrailing.None) {
            Icon(
                imageVector = if (trailing == MaigoSettingsTrailing.Chevron) {
                    MaigoIcons.ChevronRight
                } else {
                    MaigoIcons.ExternalLink
                },
                contentDescription = null,
                modifier = Modifier.size(sizes.settingsTrailingIcon).testTag(SETTINGS_TRAILING_TAG),
                tint = colors.textSecondary
            )
        }
    }
}

/** Background of a row: `rowHighlight` while lit, then transparent; snaps instead of fading without animations. */
@Composable
private fun rememberHighlight(highlighted: Boolean, highlightKey: Any?): State<Color> {
    val colors = MaigoTheme.colors
    var lit by remember(highlighted, highlightKey) { mutableStateOf(highlighted) }
    LaunchedEffect(highlighted, highlightKey) {
        if (highlighted) {
            delay(HIGHLIGHT_HOLD_MS)
            lit = false
        }
    }
    val animated = LocalAnimationsEnabled.current
    return animateColorAsState(
        targetValue = if (lit) colors.rowHighlight else Color.Transparent,
        animationSpec = if (animated) tween(HIGHLIGHT_FADE_MS) else snap(),
        label = "settingsRowHighlight"
    )
}
