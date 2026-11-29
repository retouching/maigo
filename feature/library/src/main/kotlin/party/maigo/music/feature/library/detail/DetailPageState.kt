package party.maigo.music.feature.library.detail

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import party.maigo.music.core.data.connectivity.ConnectivityState
import party.maigo.music.core.data.refresh.RefreshFailureKind
import party.maigo.music.core.data.refresh.RefreshSession
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.model.library.MenuTarget

/** What the body of an album, artist or playlist page shows. */
@Immutable
sealed interface DetailContent<out T> {
    /** The page was never fetched and its first refresh runs: skeleton blocks. */
    @Immutable
    data object Loading : DetailContent<Nothing>

    /** The page read from the cache, whatever the connection. */
    @Immutable
    data class Loaded<out T>(val value: T) : DetailContent<T>

    /** Never fetched and the device has no connection. */
    @Immutable
    data object NoConnectionEmpty : DetailContent<Nothing>

    /** Never fetched and the server does not answer while a connection exists. */
    @Immutable
    data object ServerUnreachableEmpty : DetailContent<Nothing>

    /** Never fetched and the refresh failed for another reason (server error, storage). */
    @Immutable
    data object LoadFailed : DetailContent<Nothing>
}

/**
 * The state every detail page shares: its [content], the pull indicator ([isRefreshing], set by a pull only) and the
 * refresh error notification over the content ([showRefreshError]).
 */
@Immutable
data class DetailPageState<out T>(
    val content: DetailContent<T> = DetailContent.Loading,
    val isRefreshing: Boolean = false,
    val showRefreshError: Boolean = false
)

/** What every detail page asks of its view model about loading. */
sealed interface DetailPageAction {
    /** The screen starts, first time or back from the background: a silent refresh, free when the cache is fresh. */
    data object Opened : DetailPageAction

    /** Pull to refresh: always asks the server. */
    data object Refresh : DetailPageAction

    /** « Réessayer » on the notification or on an empty state: always asks the server. */
    data object Retry : DetailPageAction

    /** The cross of the notification, or its own closing after six seconds. */
    data object DismissError : DetailPageAction
}

/**
 * The page state from the cache and the refreshes. [cached] is null until the cache was read; [Cached.value] is
 * null when the page was never fetched (an album row cached by the home does not count), so the page waits for a
 * refresh and shows the empty state of its failure.
 */
internal fun <T : Any> detailPageStateOf(
    cached: Cached<T>?,
    session: RefreshSession,
    connection: ConnectivityState
): DetailPageState<T> {
    val value = cached?.value
    val content: DetailContent<T> = when {
        value != null -> DetailContent.Loaded(value)
        cached == null -> DetailContent.Loading
        else -> when (session.emptyState(connection)) {
            null -> DetailContent.Loading
            RefreshFailureKind.NoConnection -> DetailContent.NoConnectionEmpty
            RefreshFailureKind.ServerUnreachable -> DetailContent.ServerUnreachableEmpty
            RefreshFailureKind.LoadFailed -> DetailContent.LoadFailed
        }
    }
    return DetailPageState(
        content = content,
        isRefreshing = session.isRefreshing,
        showRefreshError = session.showsError(content is DetailContent.Loaded, connection)
    )
}

/** One read of the cache: [value] is null while the page was never fetched. */
internal class Cached<out T : Any>(val value: T?)

/** A length shown as « 52 min » or « 2 h 04 ». */
@Immutable
data class DetailDuration(val hours: Int, val minutes: Int)

/** The info line of a page, « 2024, 12 titres, 52 min »; [year] is left out when null (and in the footer). */
@Immutable
data class DetailMeta(val year: Int?, val trackCount: Int, val duration: DetailDuration)

/**
 * An open « … » menu: its [target] (kept current while it shows), the [subtitle] under the name and, for a track,
 * the [artists] the menu offers to open.
 */
@Immutable
data class DetailMenuUi(
    val target: MenuTarget,
    val subtitle: String,
    val artists: ImmutableList<MaigoMenuArtist> = persistentListOf()
)

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L
private const val HALF_MINUTE_MILLIS = 30_000L
private const val MILLIS_PER_MINUTE = MILLIS_PER_SECOND * SECONDS_PER_MINUTE

/** [millis] rounded to the nearest minute, in hours and minutes. */
internal fun durationOf(millis: Long): DetailDuration {
    val minutes = (millis.coerceAtLeast(0L) + HALF_MINUTE_MILLIS) / MILLIS_PER_MINUTE
    return DetailDuration((minutes / MINUTES_PER_HOUR).toInt(), (minutes % MINUTES_PER_HOUR).toInt())
}

/** The length of one track: « 3:42 », or « 1:02:03 » past an hour. Digits only, the same in every language. */
internal fun trackDurationText(millis: Long): String {
    val seconds = millis.coerceAtLeast(0L) / MILLIS_PER_SECOND
    val hours = seconds / (SECONDS_PER_MINUTE * MINUTES_PER_HOUR)
    val minutes = seconds / SECONDS_PER_MINUTE % MINUTES_PER_HOUR
    val rest = seconds % SECONDS_PER_MINUTE
    return if (hours > 0) {
        String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, rest)
    } else {
        String.format(Locale.ROOT, "%d:%02d", seconds / SECONDS_PER_MINUTE, rest)
    }
}

/** The heart a star shows: gray with a clock while a star waits to be sent; a removal waiting shows no star. */
internal fun favoriteStateOf(favorite: Boolean, pending: Boolean): MaigoFavoriteState = when {
    !favorite -> MaigoFavoriteState.None
    pending -> MaigoFavoriteState.Pending
    else -> MaigoFavoriteState.Favorite
}
