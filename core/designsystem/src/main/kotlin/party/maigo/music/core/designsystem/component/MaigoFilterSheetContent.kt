package party.maigo.music.core.designsystem.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import kotlinx.collections.immutable.ImmutableList
import party.maigo.music.core.designsystem.R
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme

/** One chip of a filter group; [key] identifies it to the caller. */
@Immutable
data class MaigoFilterOption(val key: String, val label: String, val selected: Boolean)

/** A labelled group of chips (several can be on at once). */
@Immutable
data class MaigoFilterGroup(val label: String, val options: ImmutableList<MaigoFilterOption>)

/**
 * Content of the filter bottom sheet (validated mockup 7.4), to put inside a [MaigoBottomSheet]: the [title] (Sora
 * 17sp 700, a heading) with « Clear » ([onClear]) at the end, the optional favorites switch row ([favoritesLabel],
 * 20dp heart, [MaigoSwitch]; the whole row toggles), then each of [groups] under its label (11sp `label`) as chips on
 * `surfaceHigh` that wrap onto several lines with 6dp gaps. A chip calls [onOptionToggle] with the group index and
 * the option key. Choices apply at once: there is no confirm button.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MaigoFilterSheetContent(
    title: String,
    onClear: () -> Unit,
    favoritesLabel: String?,
    favoritesOnly: Boolean,
    onFavoritesChange: (Boolean) -> Unit,
    groups: ImmutableList<MaigoFilterGroup>,
    onOptionToggle: (groupIndex: Int, key: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = sizes.screenHorizontalPadding)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = sizes.filterHeaderVertical),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaigoTheme.typography.titleMedium,
                color = colors.text,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            ClearButton(onClear)
        }
        if (favoritesLabel != null) {
            FavoritesRow(favoritesLabel, favoritesOnly, onFavoritesChange)
        }
        groups.forEachIndexed { index, group ->
            Text(
                text = group.label,
                style = MaigoTheme.typography.labelSmall,
                color = colors.label,
                modifier = Modifier
                    .padding(top = sizes.filterGroupTop, bottom = sizes.filterGroupBottom)
                    .semantics { heading() }
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(sizes.chipGap),
                verticalArrangement = Arrangement.spacedBy(sizes.chipGap)
            ) {
                group.options.forEach { option ->
                    MaigoFilterChip(
                        text = option.label,
                        selected = option.selected,
                        onSheet = true,
                        multiSelect = true,
                        onClick = { onOptionToggle(index, option.key) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ClearButton(onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    Text(
        text = stringResource(R.string.maigo_clear),
        style = MaigoTheme.typography.labelLarge,
        color = MaigoTheme.colors.primary,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .maigoFocusRing(interactionSource, MaigoTheme.shapes.tile)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            )
    )
}

@Composable
private fun FavoritesRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val sizes = MaigoTheme.sizes
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.touchTarget)
            .maigoFocusRing(interactionSource, MaigoTheme.shapes.tile)
            .toggleable(
                value = checked,
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = sizes.filterRowVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(sizes.filterRowGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = MaigoIcons.Heart,
            contentDescription = null,
            modifier = Modifier.size(sizes.rowIcon),
            tint = MaigoTheme.colors.textSecondary
        )
        Text(
            text = label,
            style = MaigoTheme.typography.bodyLarge,
            color = MaigoTheme.colors.text,
            modifier = Modifier.weight(1f)
        )
        MaigoSwitch(checked = checked, onCheckedChange = null)
    }
}
