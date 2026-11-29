package party.maigo.music.feature.favorites

import java.util.Locale
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import party.maigo.music.core.designsystem.component.MaigoFavoriteState
import party.maigo.music.core.designsystem.component.MaigoMenuArtist
import party.maigo.music.core.designsystem.theme.coverPlaceholderFor
import party.maigo.music.core.model.favorites.FavoriteAlbum
import party.maigo.music.core.model.favorites.FavoriteArtist
import party.maigo.music.core.model.favorites.FavoriteState
import party.maigo.music.core.model.favorites.FavoriteTrack
import party.maigo.music.core.model.library.ArtistLink
import party.maigo.music.core.model.library.ArtistRole
import party.maigo.music.core.model.library.MenuTarget

private const val MILLIS_PER_SECOND = 1_000L
private const val SECONDS_PER_MINUTE = 60L
private const val MINUTES_PER_HOUR = 60L

/** The heart a favorite shows: blue, or gray with a clock while its star waits to be sent. */
internal fun FavoriteState.heart(): MaigoFavoriteState =
    if (pending) MaigoFavoriteState.Pending else MaigoFavoriteState.Favorite

/**
 * The rows of the lists. Pure, run off the composition: gradients, durations and menu targets are built here. The
 * menu targets say « favorite » (every row is one) and the open menu reads the real state and the pin.
 */
internal fun FavoriteTrack.toUi() = FavoriteTrackUi(
    key = "track-$id",
    title = title,
    artist = artist,
    durationText = durationText(durationMs),
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    favorite = state.heart(),
    menu = FavoritesMenuUi(
        target = MenuTarget.Track(
            id = id,
            title = title,
            artists = artists.map { ArtistLink(it.id, ArtistRole.ARTIST) },
            albumId = albumId,
            cover = cover,
            favorite = true,
            favoritePending = state.pending
        ),
        subtitle = artist,
        artists = menuArtists()
    )
)

/**
 * The artists a track menu opens. One artist is named by the cache or by the track's display text (the entry reads
 * « Go to artist » anyway). With several, the menu names those the cache knows; when it knows none, the first
 * still opens under the generic entry. A track with no link, its album's included, opens no artist.
 */
private fun FavoriteTrack.menuArtists(): ImmutableList<MaigoMenuArtist> {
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

internal fun FavoriteAlbum.toUi() = FavoriteAlbumUi(
    key = "album-$id",
    id = id,
    name = name,
    artist = artist,
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = FavoritesMenuUi(
        target = MenuTarget.Album(
            id = id,
            name = name,
            artist = artist,
            artistId = artistId,
            cover = cover,
            favorite = true,
            pinned = false,
            favoritePending = state.pending
        ),
        subtitle = artist
    )
)

internal fun FavoriteArtist.toUi() = FavoriteArtistUi(
    key = "artist-$id",
    id = id,
    name = name,
    albumCount = albumCount,
    cover = cover,
    placeholder = coverPlaceholderFor(cover?.coverArtId ?: id),
    menu = FavoritesMenuUi(
        target = MenuTarget.Artist(
            id = id,
            name = name,
            albumCount = albumCount,
            cover = cover,
            favorite = true,
            pinned = false,
            favoritePending = state.pending
        ),
        subtitle = ""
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
