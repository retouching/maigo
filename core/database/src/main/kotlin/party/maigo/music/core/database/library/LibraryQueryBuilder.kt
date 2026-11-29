package party.maigo.music.core.database.library

import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import party.maigo.music.core.model.library.LibraryFilters
import party.maigo.music.core.model.library.LibrarySort
import party.maigo.music.core.model.library.LibraryTab

/**
 * The page entries a library list reads: the rows listed under [keys] (`page_entries`).
 *
 * - [inSourceOrder]: in the order they came from the server, the first key first, then by position in each key (an
 *   item under two keys takes its first place). Used while a source is incomplete and for a server-sorted list.
 *   Otherwise the sort is local.
 * - [coversGenres] / [coversDecades]: the keys already hold only the chosen genres or decades, so Room does not test
 *   them again (a list from `byGenre` may carry albums without that genre link).
 * - [starsFromCache]: the keys list favorites, but Room reads every starred row of the cache, as the favorites screen
 *   does, so a star given since the list was fetched shows at once. In source order, the listed rows come first and
 *   the others after them.
 */
data class LibrarySource(
    val keys: List<String>,
    val inSourceOrder: Boolean = false,
    val coversGenres: Boolean = false,
    val coversDecades: Boolean = false,
    val starsFromCache: Boolean = false
) {
    init {
        require(keys.isNotEmpty()) { "A source reads at least one key" }
    }
}

/** A library statement and its bound arguments, in order. The arguments hold names and ids: never log them. */
data class LibraryQuery(val sql: String, val args: List<Any>) {
    fun toRoom(): SupportSQLiteQuery = SimpleSQLiteQuery(sql, args.toTypedArray())
}

/**
 * Builds the statements of the library lists. Pure. Every value (server id, keys, years, genres) is bound as an
 * argument; the SQL only holds fixed text. The rows are those of one server: the whole cache without a source, else
 * the rows the source keys list. The sort is local (`name_norm`, `created_at DESC`, `year DESC`, each served by an
 * index) or the source's arrival order, always ended by `id`, so equal values keep a stable order between two pages.
 */
object LibraryQueryBuilder {
    fun rows(
        serverId: String,
        tab: LibraryTab,
        sort: LibrarySort,
        filters: LibraryFilters,
        source: LibrarySource?
    ): LibraryQuery {
        val table = Table.of(tab)
        val alias = table.alias
        val args = mutableListOf<Any>()
        val sql = StringBuilder("SELECT ").append(table.columns).append(" FROM ").append(table.from)
        val ordered = source != null && source.inSourceOrder
        if (ordered) appendSourceOrder(sql, args, alias, serverId, source)
        sql.append(" WHERE $alias.server_id = ?")
        args += serverId
        if (source != null && !ordered && !source.starsFromCache) {
            sql.append(" AND $alias.id IN (SELECT item_id FROM page_entries WHERE server_id = ? AND page_key IN (")
                .append(placeholders(source.keys.size)).append("))")
            args += serverId
            args.addAll(source.keys)
        }
        appendFilters(sql, args, table, filters.forTab(tab), source)
        val order = when {
            !ordered -> table.order(tab.supported(sort))
            source.starsFromCache -> "e.position IS NULL, e.position, $alias.id"
            else -> "e.position, $alias.id"
        }
        sql.append(" ORDER BY ").append(order)
        return LibraryQuery(sql.toString(), args)
    }

    /**
     * Joins the arrival position `e.position`: the position in the one key, or with several keys the key's rank times
     * 10^9 plus the position, at its smallest for an item listed twice. A left join for [LibrarySource.starsFromCache].
     */
    private fun appendSourceOrder(
        sql: StringBuilder,
        args: MutableList<Any>,
        alias: String,
        serverId: String,
        source: LibrarySource
    ) {
        val join = if (source.starsFromCache) " LEFT JOIN " else " JOIN "
        if (source.keys.size == 1) {
            sql.append(join).append("page_entries AS e ON e.server_id = $alias.server_id AND e.item_id = $alias.id")
                .append(" AND e.page_key = ?")
            args += source.keys.single()
        } else {
            val ranks = source.keys.indices.joinToString(" ") { "WHEN ? THEN $it" }
            sql.append(join).append("(SELECT item_id, MIN((CASE page_key ").append(ranks)
                .append(" END) * $KEY_RANK_STEP + position) AS position FROM page_entries WHERE server_id = ? ")
                .append("AND page_key IN (").append(placeholders(source.keys.size)).append(") GROUP BY item_id)")
                .append(" AS e ON e.item_id = $alias.id")
            args.addAll(source.keys)
            args += serverId
            args.addAll(source.keys)
        }
    }

    /** More positions than any key holds. */
    private const val KEY_RANK_STEP = 1_000_000_000L

    /** How many rows [rows] reads (the sort does not change it). */
    fun count(serverId: String, tab: LibraryTab, filters: LibraryFilters, source: LibrarySource?): LibraryQuery =
        rows(serverId, tab, LibrarySort.Default, filters, source).let {
            LibraryQuery("SELECT COUNT(*) FROM (${it.sql})", it.args)
        }

    private fun appendFilters(
        sql: StringBuilder,
        args: MutableList<Any>,
        table: Table,
        filters: LibraryFilters,
        source: LibrarySource?
    ) {
        val alias = table.alias
        if ((filters.favoritesOnly || source?.starsFromCache == true) &&
            table.hasStars
        ) {
            sql.append(" AND $alias.starred_at IS NOT NULL")
        }
        if (filters.decades.isNotEmpty() && table.hasYear && source?.coversDecades != true) {
            val ranges = filters.decades.sortedByDescending { it.first }.joinToString(" OR ") { decade ->
                args += decade.first
                val last = decade.last
                if (last == null) {
                    "($alias.year >= ?)"
                } else {
                    args += last
                    "($alias.year >= ? AND $alias.year <= ?)"
                }
            }
            sql.append(" AND (").append(ranges).append(")")
        }
        val genreTest = table.genreTest
        if (filters.genres.isNotEmpty() && genreTest != null && source?.coversGenres != true) {
            val genres = filters.genres.sorted()
            sql.append(" AND ").append(genreTest).append(" AND g.genre_id IN (")
                .append(placeholders(genres.size)).append("))")
            args.addAll(genres)
        }
    }

    private fun placeholders(count: Int) = List(count) { "?" }.joinToString(", ")

    /** What differs between the four lists: the table, the columns of its row and its filters. */
    private enum class Table(
        val alias: String,
        val from: String,
        val columns: String,
        val hasStars: Boolean,
        val hasYear: Boolean,
        /** An open `EXISTS (` test, closed after its genre list. */
        val genreTest: String?
    ) {
        Albums(
            alias = "a",
            from = "albums AS a",
            columns = "a.id AS id, a.name AS name, a.display_artist AS display_artist, a.year AS year, " +
                "a.cover_art_id AS cover_art_id, a.starred_at AS starred_at, " +
                "(SELECT aa.artist_id FROM album_artists AS aa WHERE aa.server_id = a.server_id " +
                "AND aa.owner_id = a.id AND aa.role = 'ALBUM_ARTIST' ORDER BY aa.position LIMIT 1) AS artist_id",
            hasStars = true,
            hasYear = true,
            genreTest = "EXISTS (SELECT 1 FROM album_genres AS g WHERE g.server_id = a.server_id AND g.owner_id = a.id"
        ),
        Artists(
            alias = "ar",
            from = "artists AS ar",
            columns = "ar.id AS id, ar.name AS name, ar.album_count AS album_count, " +
                "ar.cover_art_id AS cover_art_id, ar.starred_at AS starred_at",
            hasStars = true,
            hasYear = false,
            // An artist's genres are those of its cached albums.
            genreTest = "EXISTS (SELECT 1 FROM album_artists AS aa JOIN album_genres AS g " +
                "ON g.server_id = aa.server_id AND g.owner_id = aa.owner_id " +
                "WHERE aa.server_id = ar.server_id AND aa.artist_id = ar.id"
        ),
        Playlists(
            alias = "p",
            from = "playlists AS p",
            columns = "p.id AS id, p.name AS name, p.owner_name AS owner_name, p.song_count AS song_count, " +
                "p.cover_art_id AS cover_art_id",
            hasStars = false,
            hasYear = false,
            genreTest = null
        ),
        Tracks(
            alias = "t",
            from = "tracks AS t",
            // The artist ids come with their position, so the order survives group_concat (see LibraryDao).
            columns = "t.id AS id, t.title AS title, t.display_artist AS display_artist, t.album_id AS album_id, " +
                "t.duration_ms AS duration_ms, t.year AS year, t.starred_at AS starred_at, " +
                "COALESCE(t.cover_art_id, (SELECT al.cover_art_id FROM albums AS al " +
                "WHERE al.server_id = t.server_id AND al.id = t.album_id)) AS cover_art_id, " +
                "(SELECT group_concat(printf('%05d', ta.position) || ta.artist_id, char(31)) " +
                "FROM track_artists AS ta WHERE ta.server_id = t.server_id AND ta.owner_id = t.id " +
                "AND ta.role = 'ARTIST') AS artist_ids",
            hasStars = true,
            hasYear = true,
            genreTest = "EXISTS (SELECT 1 FROM track_genres AS g WHERE g.server_id = t.server_id AND g.owner_id = t.id"
        );

        fun order(sort: LibrarySort): String = when (this) {
            Albums -> when (sort) {
                LibrarySort.AToZ -> "a.name_norm, a.id"
                LibrarySort.RecentlyAdded -> "a.created_at DESC, a.id DESC"
                LibrarySort.Year -> "a.year DESC, a.name_norm, a.id"
            }
            Tracks -> when (sort) {
                LibrarySort.AToZ -> "t.title_norm, t.id"
                LibrarySort.RecentlyAdded -> "t.created_at DESC, t.id DESC"
                LibrarySort.Year -> "t.year DESC, t.title_norm, t.id"
            }
            Artists -> "ar.name_norm, ar.id"
            Playlists -> "p.name COLLATE NOCASE, p.id"
        }

        companion object {
            fun of(tab: LibraryTab) = when (tab) {
                LibraryTab.Albums -> Albums
                LibraryTab.Artists -> Artists
                LibraryTab.Playlists -> Playlists
                LibraryTab.Tracks -> Tracks
            }
        }
    }
}
