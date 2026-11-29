package party.maigo.music.feature.library.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import party.maigo.music.core.designsystem.component.MaigoDetailSkeleton
import party.maigo.music.core.designsystem.component.MaigoDetailSkeletonKind
import party.maigo.music.core.designsystem.component.MaigoEmptyState
import party.maigo.music.core.designsystem.component.MaigoItemMenuCallbacks
import party.maigo.music.core.designsystem.component.MaigoItemMenuSheet
import party.maigo.music.core.designsystem.component.MaigoNotificationHost
import party.maigo.music.core.designsystem.component.MaigoPullToRefreshBox
import party.maigo.music.core.designsystem.component.MaigoTopBar
import party.maigo.music.core.designsystem.icon.MaigoIcons
import party.maigo.music.core.designsystem.theme.MaigoTheme
import party.maigo.music.feature.library.R

/** Test tags of the detail pages. */
object DetailTags {
    const val LIST = "detail_list"
    const val EMPTY_STATE = "detail_empty_state"
    const val REFRESH_ERROR = "detail_refresh_error"
}

private const val TYPE_SKELETON = "skeleton"
private const val TYPE_EMPTY = "empty"

/** The two sentences of a page never fetched: no connection, and a server that does not answer. */
@Immutable
internal data class DetailEmptyTexts(val noConnection: String, val serverUnreachable: String)

/**
 * The frame every detail page shares (mockups 2.1 to 2.7): a top bar with the back arrow only, then one list inside
 * a pull to refresh, so a pull works in every state. The list shows the [skeleton] while loading, the [loaded] items
 * once cached, or the empty state of the failure with « Réessayer ». The refresh error slides in over the top as a
 * notification, without moving the list; [overlay] holds the « … » menu.
 */
@Suppress("LongParameterList")
@Composable
internal fun <T> DetailPageScaffold(
    page: DetailPageState<T>,
    emptyTexts: DetailEmptyTexts,
    skeleton: MaigoDetailSkeletonKind,
    onBack: () -> Unit,
    onPageAction: (DetailPageAction) -> Unit,
    modifier: Modifier = Modifier,
    overlay: @Composable BoxScope.() -> Unit = {},
    loaded: LazyListScope.(T) -> Unit
) {
    val sizes = MaigoTheme.sizes
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaigoTheme.colors.background)
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding()) {
            MaigoTopBar(onBack = onBack, modifier = Modifier.padding(horizontal = sizes.screenHorizontalPadding))
            MaigoPullToRefreshBox(
                isRefreshing = page.isRefreshing,
                onRefresh = { onPageAction(DetailPageAction.Refresh) },
                modifier = Modifier.weight(1f)
            ) {
                val refreshLabel = stringResource(R.string.library_action_refresh)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag(DetailTags.LIST)
                        .semantics {
                            // Pull is a gesture: screen readers get the same refresh as a custom action.
                            customActions = listOf(
                                CustomAccessibilityAction(refreshLabel) {
                                    onPageAction(DetailPageAction.Refresh)
                                    true
                                }
                            )
                        },
                    contentPadding = PaddingValues(bottom = sizes.screenBottomPadding)
                ) {
                    detailItems(page.content, emptyTexts, skeleton, onPageAction, loaded)
                }
            }
        }
        MaigoNotificationHost(
            visible = page.showRefreshError,
            text = stringResource(R.string.library_refresh_error),
            actionLabel = stringResource(R.string.library_retry),
            onAction = { onPageAction(DetailPageAction.Retry) },
            onDismiss = { onPageAction(DetailPageAction.DismissError) },
            modifier = Modifier
                .statusBarsPadding()
                .then(if (page.showRefreshError) Modifier.testTag(DetailTags.REFRESH_ERROR) else Modifier)
        )
        overlay()
    }
}

private fun <T> LazyListScope.detailItems(
    content: DetailContent<T>,
    emptyTexts: DetailEmptyTexts,
    skeleton: MaigoDetailSkeletonKind,
    onPageAction: (DetailPageAction) -> Unit,
    loaded: LazyListScope.(T) -> Unit
) {
    when (content) {
        DetailContent.Loading -> item(key = "skeleton", contentType = TYPE_SKELETON) { MaigoDetailSkeleton(skeleton) }
        is DetailContent.Loaded -> loaded(content.value)
        DetailContent.NoConnectionEmpty -> item(key = "offline", contentType = TYPE_EMPTY) {
            DetailEmptyState(
                icon = MaigoIcons.WifiOff,
                title = stringResource(R.string.library_offline_title),
                body = emptyTexts.noConnection,
                onRetry = { onPageAction(DetailPageAction.Retry) }
            )
        }
        DetailContent.ServerUnreachableEmpty -> item(key = "server-unreachable", contentType = TYPE_EMPTY) {
            DetailEmptyState(
                icon = MaigoIcons.ServerOff,
                title = stringResource(R.string.library_server_unreachable_title),
                body = emptyTexts.serverUnreachable,
                onRetry = { onPageAction(DetailPageAction.Retry) }
            )
        }
        DetailContent.LoadFailed -> item(key = "failed", contentType = TYPE_EMPTY) {
            DetailEmptyState(
                icon = MaigoIcons.CircleAlert,
                title = stringResource(R.string.library_load_failed),
                body = null,
                onRetry = { onPageAction(DetailPageAction.Retry) }
            )
        }
    }
}

@Composable
private fun DetailEmptyState(icon: ImageVector, title: String, body: String?, onRetry: () -> Unit) {
    MaigoEmptyState(
        icon = icon,
        title = title,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = MaigoTheme.sizes.detailEmptyStateTop)
            .testTag(DetailTags.EMPTY_STATE),
        body = body,
        actionLabel = stringResource(R.string.library_retry),
        onAction = onRetry
    )
}

/** « 2024, 12 titres, 52 min », or « 12 titres, 52 min » without a year (the footer). */
@Composable
internal fun detailMetaText(year: Int?, trackCount: Int, duration: DetailDuration): String {
    val tracks = pluralStringResource(R.plurals.library_tracks, trackCount, trackCount)
    val length = if (duration.hours > 0) {
        stringResource(R.string.library_duration_hours, duration.hours, duration.minutes)
    } else {
        stringResource(R.string.library_duration_minutes, duration.minutes)
    }
    return remember(year, tracks, length) { listOfNotNull(year?.toString(), tracks, length).joinToString(", ") }
}

/**
 * The open « … » menu of a detail page. Favorite and pin keep it open (the view model feeds the updated target);
 * the « go to » entries open their page, then the sheet closes through [onDismiss]. [subtitle] is the line under the
 * name, [DetailMenuUi.subtitle] unless the page words it from a plural (an artist's albums, a playlist's tracks).
 */
@Suppress("LongParameterList")
@Composable
internal fun DetailMenuSheet(
    menu: DetailMenuUi,
    onFavorite: () -> Unit,
    onPin: () -> Unit,
    onGoToAlbum: (String) -> Unit,
    onGoToArtist: (String) -> Unit,
    onDismiss: () -> Unit,
    subtitle: String = menu.subtitle
) {
    val callbacks = remember(onFavorite, onPin, onGoToAlbum, onGoToArtist, onDismiss) {
        MaigoItemMenuCallbacks(
            onFavorite = onFavorite,
            onPin = onPin,
            onGoToAlbum = onGoToAlbum,
            onGoToArtist = onGoToArtist,
            onDismiss = onDismiss
        )
    }
    MaigoItemMenuSheet(target = menu.target, subtitle = subtitle, artists = menu.artists, callbacks = callbacks)
}
