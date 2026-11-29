package party.maigo.music.core.model.library

import androidx.compose.runtime.Immutable
import party.maigo.music.core.model.detail.TrackItem
import party.maigo.music.core.model.home.CoverArt

/** The lists of the library tab. */
enum class LibraryTab {
    Albums,
    Artists,
    Playlists,
    Tracks;

    /** The sorts this tab offers, the default first. */
    val sorts: List<LibrarySort>
        get() = when (this) {
            Albums, Tracks -> LibrarySort.entries
            Artists, Playlists -> listOf(LibrarySort.AToZ)
        }

    /** [sort] when this tab offers it, else the default. */
    fun supported(sort: LibrarySort): LibrarySort = if (sort in sorts) sort else LibrarySort.Default
}

/** The orders of a library list: by name, latest added first, or newest year first. */
enum class LibrarySort {
    AToZ,
    RecentlyAdded,
    Year;

    companion object {
        val Default = AToZ
    }
}

/**
 * A range of release years for the year filter. [first] and [last] are included; [last] is null for no upper bound.
 * An unknown year (null or 0) is in no decade. [key] is a stable text for page keys and navigation arguments.
 */
sealed interface Decade {
    val first: Int
    val last: Int?
    val key: String

    fun contains(year: Int?): Boolean = year != null && year >= first && (last?.let { year <= it } ?: true)

    /** 2020 and later. */
    data object From2020 : Decade {
        override val first = 2020
        override val last: Int? = null
        override val key = "from2020"
    }

    data object Y2010s : Decade {
        override val first = 2010
        override val last: Int? = 2019
        override val key = "2010s"
    }

    data object Y2000s : Decade {
        override val first = 2000
        override val last: Int? = 2009
        override val key = "2000s"
    }

    data object Before2000 : Decade {
        override val first = 1
        override val last: Int? = 1999
        override val key = "before2000"
    }

    /** The ten years from [start], as the home's « 1990s » card sets it. */
    data class Exact(val start: Int) : Decade {
        override val first: Int get() = start
        override val last: Int? get() = start + 9
        override val key: String get() = "$EXACT_PREFIX$start"
    }

    companion object {
        private const val EXACT_PREFIX = "exact"

        /**
         * The decades the filter sheet always offers, newest first. Lazy: the objects implement this interface, so
         * building the list while the interface initializes would read them before they exist.
         */
        val Choices: List<Decade> by lazy { listOf(From2020, Y2010s, Y2000s, Before2000) }

        fun fromKey(key: String): Decade? = Choices.firstOrNull { it.key == key }
            ?: key.removePrefix(EXACT_PREFIX).takeIf { key.startsWith(EXACT_PREFIX) }?.toIntOrNull()?.let(::Exact)
    }
}

/**
 * The filters of a library list. Albums and tracks use all of them, artists the favorites and the genres, playlists
 * none ([forTab]). Several decades or genres match any of them.
 */
@Immutable
data class LibraryFilters(
    val favoritesOnly: Boolean = false,
    val decades: Set<Decade> = emptySet(),
    val genres: Set<String> = emptySet()
) {
    /** One per chosen value: the number the « Filters » pill shows. */
    val activeCount: Int get() = (if (favoritesOnly) 1 else 0) + decades.size + genres.size

    val isActive: Boolean get() = activeCount > 0

    /** Only the filters [tab] offers. */
    fun forTab(tab: LibraryTab): LibraryFilters = when (tab) {
        LibraryTab.Albums, LibraryTab.Tracks -> this
        LibraryTab.Artists -> copy(decades = emptySet())
        LibraryTab.Playlists -> None
    }

    companion object {
        val None = LibraryFilters()
    }
}

/** How the albums of the library show. */
enum class LibraryViewMode { Grid, List }

/** One row of a library list. [key] is unique across kinds, for the lazy lists. */
sealed interface LibraryItem {
    val id: String
    val key: String
}

/** An album row: [artist] is the display artist, [artistId] its first album artist when known. */
@Immutable
data class AlbumItem(
    override val id: String,
    val name: String,
    val artist: String,
    val artistId: String?,
    val year: Int?,
    val cover: CoverArt?,
    val favorite: Boolean
) : LibraryItem {
    override val key: String get() = "album-$id"
}

/** An artist row. [cover] is null when the artist has no image (gradient and silhouette). */
@Immutable
data class ArtistItem(
    override val id: String,
    val name: String,
    val albumCount: Int,
    val cover: CoverArt?,
    val favorite: Boolean
) : LibraryItem {
    override val key: String get() = "artist-$id"
}

/** A playlist row. [owner] is a server account name: never log it. */
@Immutable
data class PlaylistItem(
    override val id: String,
    val name: String,
    val owner: String?,
    val songCount: Int,
    val cover: CoverArt?
) : LibraryItem {
    override val key: String get() = "playlist-$id"
}

/** A track row, the same model as on the album and playlist pages. */
@Immutable
data class LibraryTrackItem(val track: TrackItem) : LibraryItem {
    override val id: String get() = track.id
    override val key: String get() = "track-$id"
}

/** A genre of the server, with its album count from `getGenres` (0 until that list is fetched). */
@Immutable
data class Genre(val name: String, val albumCount: Int)
