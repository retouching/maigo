package party.maigo.music.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoFilterChip
import party.maigo.music.core.designsystem.component.MaigoFilterChipRow
import party.maigo.music.core.designsystem.component.MaigoSortMenu
import party.maigo.music.core.designsystem.component.MaigoToolIconPill
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchSort

private val RecentIcon = 20.dp
private val RecentRemoveIcon = 16.dp
private val RecentGap = 14.dp

/** « See all » and « Clear »: 13sp `primary`, 48dp touch area, lowered to sit on the line of the section title. */
@Composable
internal fun HeaderAction(text: String, onClick: () -> Unit) {
    val sizes = MaigoTheme.sizes
    Text(
        text = text,
        style = MaigoTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
        color = MaigoTheme.colors.primary,
        maxLines = 1,
        modifier = Modifier
            .offset(y = (sizes.sectionTop - sizes.sectionBottom) / 2)
            .minimumInteractiveComponentSize()
            .clip(MaigoTheme.shapes.pill)
            .clickable(role = Role.Button, onClick = onClick)
    )
}

/** One recent search: the clock, the text (a tap runs it again) and the cross that forgets it. */
@Composable
internal fun RecentRow(text: String, onAction: (SearchAction) -> Unit) {
    val sizes = MaigoTheme.sizes
    val colors = MaigoTheme.colors
    val removeLabel = stringResource(R.string.search_remove, text)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = sizes.touchTarget)
            .clickable(role = Role.Button) { onAction(SearchAction.SelectRecent(text)) }
            .padding(start = sizes.screenHorizontalPadding),
        horizontalArrangement = Arrangement.spacedBy(RecentGap),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = MaigoIcons.Clock,
            contentDescription = null,
            modifier = Modifier.size(RecentIcon),
            tint = colors.textSecondary
        )
        Text(
            text = text,
            style = MaigoTheme.typography.bodyLarge,
            color = colors.text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .minimumInteractiveComponentSize()
                .clip(CircleShape)
                .clickable(role = Role.Button) { onAction(SearchAction.DeleteRecent(text)) }
                .semantics { contentDescription = removeLabel },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = MaigoIcons.X,
                contentDescription = null,
                modifier = Modifier.size(RecentRemoveIcon),
                tint = colors.textSecondary
            )
        }
        Spacer(Modifier.size(MaigoTheme.spacing.s4))
    }
}

/** The chips and, at their end, the sort button (blue while another sort than Relevance is on). */
@Composable
internal fun SearchChips(state: SearchUiState, onAction: (SearchAction) -> Unit) {
    val sizes = MaigoTheme.sizes
    var sortOpen by rememberSaveable { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = sizes.screenHorizontalPadding)
            .testTag(SearchTags.CHIPS),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MaigoFilterChipRow {
            SearchFilter.entries.forEach { filter ->
                MaigoFilterChip(
                    text = stringResource(filter.label()),
                    selected = filter == state.filter,
                    onClick = { onAction(SearchAction.SelectFilter(filter)) }
                )
            }
        }
        Spacer(Modifier.weight(1f))
        Box {
            val sortLabel = stringResource(state.sort.label())
            val description = stringResource(R.string.search_sort_description, sortLabel)
            MaigoToolIconPill(
                icon = MaigoIcons.ArrowUpDown,
                contentDescription = description,
                active = state.sort != SearchSort.Relevance,
                onClick = { sortOpen = true },
                modifier = Modifier.testTag(SearchTags.SORT)
            )
            if (sortOpen) {
                val labels = SearchSort.entries.map { stringResource(it.label()) }
                MaigoSortMenu(
                    options = remember(labels) { labels.toImmutableList() },
                    selectedIndex = state.sort.ordinal,
                    onSelect = { onAction(SearchAction.SelectSort(SearchSort.entries[it])) },
                    onDismiss = { sortOpen = false }
                )
            }
        }
    }
}

private fun SearchFilter.label(): Int = when (this) {
    SearchFilter.All -> R.string.search_all
    SearchFilter.Tracks -> R.string.search_tracks
    SearchFilter.Artists -> R.string.search_artists
    SearchFilter.Albums -> R.string.search_albums
}

private fun SearchSort.label(): Int = when (this) {
    SearchSort.Relevance -> R.string.search_sort_relevance
    SearchSort.AToZ -> R.string.search_sort_a_z
    SearchSort.Year -> R.string.search_sort_year
}
