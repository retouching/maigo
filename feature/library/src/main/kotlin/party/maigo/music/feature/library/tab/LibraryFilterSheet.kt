package party.maigo.music.feature.library.tab

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoBottomSheet
import party.maigo.music.core.designsystem.component.MaigoFilterGroup
import party.maigo.music.core.designsystem.component.MaigoFilterOption
import party.maigo.music.core.designsystem.component.MaigoFilterSheetContent
import party.maigo.music.core.model.library.Decade
import party.maigo.music.feature.library.R

/**
 * The filter sheet of a tab (validated mockup 7.4): « Favorites only », the decades when the tab has a year filter
 * (albums, tracks) and the genres of Room. Each choice applies at once; « Clear » resets them all.
 */
@Composable
internal fun LibraryFilterSheet(sheet: LibraryFilterSheetUi, onAction: (LibraryAction) -> Unit, onDismiss: () -> Unit) {
    val yearLabel = stringResource(R.string.library_filter_year)
    val genreLabel = stringResource(R.string.library_filter_genre)
    val decadeLabels = sheet.decades.map { decadeLabel(it.value) }
    val groups = remember(sheet, yearLabel, genreLabel, decadeLabels) {
        listOfNotNull(
            sheet.decades.takeIf { it.isNotEmpty() }?.let { decades ->
                MaigoFilterGroup(
                    yearLabel,
                    decades.mapIndexed { index, choice ->
                        MaigoFilterOption(choice.value.key, decadeLabels[index], choice.selected)
                    }.toImmutableList()
                )
            },
            sheet.genres.takeIf { it.isNotEmpty() }?.let { genres ->
                MaigoFilterGroup(
                    genreLabel,
                    genres.map { MaigoFilterOption(it.value, it.value, it.selected) }.toImmutableList()
                )
            }
        ).toImmutableList()
    }
    MaigoBottomSheet(onDismiss = onDismiss, modifier = Modifier.testTag(LibraryTags.FILTER_SHEET)) {
        MaigoFilterSheetContent(
            title = stringResource(R.string.library_filters),
            onClear = { onAction(LibraryAction.ClearFilters) },
            favoritesLabel = stringResource(R.string.library_favorites_only),
            favoritesOnly = sheet.favoritesOnly,
            onFavoritesChange = { onAction(LibraryAction.SetFavoritesOnly(it)) },
            groups = groups,
            onOptionToggle = { index, key ->
                // The year group comes first when the tab has one; the genres are always last.
                if (index == 0 && sheet.decades.isNotEmpty()) {
                    Decade.fromKey(key)?.let { onAction(LibraryAction.ToggleDecade(it)) }
                } else {
                    onAction(LibraryAction.ToggleGenre(key))
                }
            }
        )
    }
}

/** « 2020 and later », « 2010 to 2019 »…, or « 1990 to 1999 » for the exact decade set by the home. */
@Composable
internal fun decadeLabel(decade: Decade): String = when (decade) {
    Decade.From2020 -> stringResource(R.string.library_decade_from_2020)
    Decade.Y2010s -> stringResource(R.string.library_decade_2010s)
    Decade.Y2000s -> stringResource(R.string.library_decade_2000s)
    Decade.Before2000 -> stringResource(R.string.library_decade_before_2000)
    is Decade.Exact -> stringResource(R.string.library_decade_range, decade.first, decade.last ?: decade.first)
}
