package party.maigo.music.core.database.search

import party.maigo.music.core.common.text.SearchNormalizer

/** How many hits of each kind a search returns, best first. A negative count is read as 0. */
data class SearchLimits(val tracks: Int, val albums: Int, val artists: Int) {
    internal fun of(kind: String): Int = when (kind) {
        "track" -> tracks
        "album" -> albums
        else -> artists
    }.coerceAtLeast(0)
}

/** A parameterized SQL statement: [sql] holds only `?` placeholders, every value is in [args]. */
class SearchSql(val sql: String, val args: List<Any>)

/**
 * Builds the search statement over tracks, albums and artists of one server. Pure: no database access.
 *
 * - The query is normalized by [SearchNormalizer]. User text only ever travels as bound arguments.
 * - 3 code points or more: FTS5 trigram `MATCH` on a single quoted phrase (a substring match), through
 *   [ftsPhrase] so quotes, `*`, `NOT`, `NEAR` and the like are plain text.
 * - 1 or 2 code points (the trigram tokenizer matches nothing below 3): two selects per table. The name prefix
 *   is a range on the `(server_id, *_norm)` index (`>= q AND < upperBound(q)`, bytewise like the BINARY
 *   collation), so it is an index search. The word start (`LIKE '% q%'`) and the artist column have no index
 *   and scan the rows of the server: fine at library scale, to revisit if a 100k track library feels slow.
 * - `rank`, lower is better: 0 exact name, 1000 name starts with the query, 1500 artist equals the query,
 *   2000 any other match, plus the `bm25` score (a small negative number) for trigram matches, with weights
 *   title 10, artist 5, album name 3. Ties are ordered by `kind`, then `id`, so the result is stable.
 * - With [SearchLimits] each kind is cut on its own, best first, in a subselect before the `UNION ALL`, so a kind
 *   with many good matches never hides another.
 */
object SearchQueryBuilder {
    private const val MIN_TRIGRAM_LENGTH = 3
    private const val LIKE = "LIKE ? ESCAPE '\\'"

    private class Source(
        val kind: String,
        val table: String,
        val nameColumn: String,
        val artistColumn: String?,
        val weights: String
    )

    private val sources = listOf(
        Source("track", "tracks", "title_norm", "display_artist_norm", "10.0, 5.0"),
        Source("album", "albums", "name_norm", "display_artist_norm", "3.0, 5.0"),
        Source("artist", "artists", "name_norm", null, "5.0")
    )

    /** The kinds a trigram query can use: the tables whose FTS5 index exists. */
    val allKinds: Set<String> = sources.map { it.kind }.toSet()

    /**
     * Returns null when the query is blank once normalized. A trigram query only reads the kinds in
     * [healthyKinds] (the tables whose index setup succeeded); a short query reads the base tables and ignores it.
     * A negative [limit] counts as 0 (SQLite reads a negative `LIMIT` as no limit).
     */
    fun build(serverId: String, rawQuery: String, limit: Int, healthyKinds: Set<String> = allKinds): SearchSql? =
        buildFor(serverId, SearchNormalizer.normalize(rawQuery), healthyKinds, null, limit)

    /** Like the overload with one limit, but each kind is limited by [limits] on its own. */
    fun build(
        serverId: String,
        rawQuery: String,
        limits: SearchLimits,
        healthyKinds: Set<String> = allKinds
    ): SearchSql? = buildFor(serverId, SearchNormalizer.normalize(rawQuery), healthyKinds, limits, 0)

    private fun buildFor(
        serverId: String,
        query: String,
        healthyKinds: Set<String>,
        limits: SearchLimits?,
        limit: Int
    ): SearchSql? {
        if (query.isEmpty()) return null
        val useTrigram = query.codePointCount(0, query.length) >= MIN_TRIGRAM_LENGTH
        val args = mutableListOf<Any>()
        val groups = sources.mapNotNull { source ->
            val selects = when {
                !useTrigram -> listOf(
                    prefixSelect(source, serverId, query, args),
                    scanSelect(source, serverId, query, args)
                )
                source.kind in healthyKinds -> listOf(trigramSelect(source, serverId, query, args))
                else -> emptyList()
            }
            val union = selects.joinToString(" UNION ALL ")
            when {
                selects.isEmpty() -> null
                limits == null -> union
                else -> {
                    args += limits.of(source.kind)
                    "SELECT kind, id, rank FROM (SELECT kind, id, rank FROM ($union) ORDER BY rank, id LIMIT ?)"
                }
            }
        }
        val all = "SELECT kind, id, rank FROM (${groups.joinToString(" UNION ALL ")}) ORDER BY rank, kind, id"
        if (limits == null) args += limit.coerceAtLeast(0)
        return if (groups.isEmpty()) null else SearchSql(if (limits == null) "$all LIMIT ?" else all, args)
    }

    /** A quoted FTS5 phrase: `"` doubled, everything else (`*`, `NOT`, `NEAR`, `:`...) is literal inside quotes. */
    fun ftsPhrase(text: String): String = "\"" + text.replace("\"", "\"\"") + "\""

    /**
     * The smallest string above every string starting with [prefix] in UTF-8 byte order (the order of code
     * points): the last code point incremented, skipping the surrogate gap. A trailing U+10FFFF is dropped first.
     */
    fun upperBound(prefix: String): String? {
        val points = prefix.codePoints().toArray().toMutableList()
        while (points.isNotEmpty() && points.last() == Character.MAX_CODE_POINT) points.removeAt(points.lastIndex)
        if (points.isEmpty()) return null
        val last = points.removeAt(points.lastIndex)
        points += if (last == SURROGATE_START - 1) SURROGATE_END + 1 else last + 1
        return buildString { points.forEach { appendCodePoint(it) } }
    }

    private const val SURROGATE_START = 0xD800
    private const val SURROGATE_END = 0xDFFF

    private fun trigramSelect(source: Source, serverId: String, query: String, args: MutableList<Any>): String {
        val fts = "${source.table}_fts"
        val name = "t.${source.nameColumn}"
        val artistBranch = source.artistColumn?.let { column -> "WHEN t.$column = ? THEN 1500 " }.orEmpty()
        args += query
        args += escapeLike(query) + "%"
        if (artistBranch.isNotEmpty()) args += query
        args += ftsPhrase(query)
        args += serverId
        return "SELECT '${source.kind}' AS kind, t.id AS id, " +
            "CASE WHEN $name = ? THEN 0 WHEN $name $LIKE THEN 1000 $artistBranch" +
            "ELSE 2000 END + bm25($fts, ${source.weights}) AS rank " +
            "FROM $fts JOIN ${source.table} t ON t.rowid = $fts.rowid " +
            "WHERE $fts MATCH ? AND t.server_id = ?"
    }

    /** Name prefix of 1 or 2 characters: an index range on the `(server_id, name_norm, id)` sort indexes. */
    private fun prefixSelect(source: Source, serverId: String, query: String, args: MutableList<Any>): String {
        val name = source.nameColumn
        args += query
        args += serverId
        val range = range(name, query, args)
        return "SELECT '${source.kind}' AS kind, t.id AS id, " +
            "CASE WHEN t.$name = ? THEN 0 ELSE 1000 END AS rank " +
            "FROM ${source.table} t WHERE t.server_id = ? AND $range"
    }

    /** Word starts in the name, and prefix or word starts in the artist: scans the server's rows. */
    private fun scanSelect(source: Source, serverId: String, query: String, args: MutableList<Any>): String {
        val name = source.nameColumn
        val prefix = escapeLike(query) + "%"
        val wordStart = "% " + escapeLike(query) + "%"
        val artist = source.artistColumn
        val artistTier = if (artist != null) "CASE WHEN t.$artist = ? THEN 1500 ELSE 2000 END" else "2000"
        if (artist != null) args += query
        args += serverId
        val range = range(name, query, args)
        args += wordStart
        val artistCondition = if (artist != null) {
            args += prefix
            args += wordStart
            " OR t.$artist $LIKE OR t.$artist $LIKE"
        } else {
            ""
        }
        return "SELECT '${source.kind}' AS kind, t.id AS id, $artistTier AS rank " +
            "FROM ${source.table} t WHERE t.server_id = ? AND NOT ($range) " +
            "AND (t.$name $LIKE$artistCondition)"
    }

    /** `name >= q AND name < upperBound(q)`, or only the lower bound when nothing is above the prefix. */
    private fun range(column: String, query: String, args: MutableList<Any>): String {
        args += query
        val upper = upperBound(query) ?: return "t.$column >= ?"
        args += upper
        return "t.$column >= ? AND t.$column < ?"
    }

    private fun escapeLike(text: String): String = text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_")
}
