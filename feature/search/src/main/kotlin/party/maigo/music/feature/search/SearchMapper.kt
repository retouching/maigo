package party.maigo.music.feature.search

import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.MenuTarget
import party.maigo.music.core.model.search.SearchAlbum
import party.maigo.music.core.model.search.SearchArtist
import party.maigo.music.core.model.search.SearchFilter
import party.maigo.music.core.model.search.SearchResults
import party.maigo.music.core.model.search.SearchTrack

/** How many rows of each kind the « All » chip shows before « See all ». */
internal const val ALL_PREVIEW = 3

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L

/**
 * The rows for results already filtered and sorted by `arranged`. Pure, run off the composition: gradients,
 * durations and menu targets are built here. The menu targets start unstarred and unpinned; the open menu reads the
 * real state. Under [SearchFilter.All] each kind keeps [ALL_PREVIEW] rows.
 */
internal fun SearchResults.toUi(filter: SearchFilter): SearchResultsUi {
    val preview = filter == SearchFilter.All
    fun <T> List<T>.shown() = if (preview) take(ALL_PREVIEW) else this
    return SearchResultsUi(
        tracks = tracks.shown().map { it.toUi() }.toImmutableList(),
        artists = artists.shown().map { it.toUi() }.toImmutableList(),
        albums = albums.shown().map { it.toUi() }.toImmutableList(),
        moreTracks = preview && tracks.size > ALL_PREVIEW,
        moreArtists = preview && artists.size > ALL_PREVIEW,
        moreAlbums = preview && albums.size > ALL_PREVIEW
    )
}

private fun SearchTrack.toUi() = SearchTrackUi(
    key = "track-$id",
    title = title,
    artist = artist,
    durationText = durationText(durationMs),
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = SearchMenuUi(
        target = MenuTarget.Track(
            id = id,
            title = title,
            artists = artists.map { ArtistLink(it.id, ArtistRole.ARTIST) },
            albumId = albumId,
            cover = cover,
            favorite = false
        ),
        subtitle = artist,
        artists = menuArtists()
    )
)

/**
 * The artists a track menu opens. One artist is named by the cache or by the track's display text (the entry reads
 * « Go to artist » anyway). With several, the menu names those the cache knows; when it knows none, the first
 * still opens under the generic entry. A track without link opens no artist.
 */
private fun SearchTrack.menuArtists(): ImmutableList<MaigoMenuArtist> {
    val first = artists.firstOrNull() ?: return persistentListOf()
    return if (artists.size == 1) {
        persistentListOf(MaigoMenuArtist(first.id, first.name.ifEmpty { artist }))
    } else {
        artists.filter { it.name.isNotEmpty() }
            .map { MaigoMenuArtist(it.id, it.name) }
            .ifEmpty { listOf(MaigoMenuArtist(first.id, artist)) }
            .toImmutableList()
    }
}

private fun SearchArtist.toUi() = SearchArtistUi(
    key = "artist-$id",
    id = id,
    name = name,
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = SearchMenuUi(
        target = MenuTarget.Artist(id, name, albumCount, cover, favorite = false, pinned = false),
        subtitle = ""
    )
)

private fun SearchAlbum.toUi() = SearchAlbumUi(
    key = "album-$id",
    id = id,
    name = name,
    artist = artist,
    year = year?.takeIf { it > 0 },
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = SearchMenuUi(
        target = MenuTarget.Album(id, name, artist, artistId = artistId, cover, favorite = false, pinned = false),
        subtitle = artist
    )
)

/** The length of one track: « 3:42 », or « 1:02:03 » past an hour. Digits only, the same in every language. */
internal fun durationText(millis: Long): String {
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
