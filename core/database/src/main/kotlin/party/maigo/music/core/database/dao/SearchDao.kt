package party.maigo.music.core.database.dao

import android.database.sqlite.SQLiteException
import androidx.room.Dao
import androidx.room.RawQuery
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteQuery
import party.maigo.music.core.database.search.SearchLimits
import party.maigo.music.core.database.search.SearchQueryBuilder
import party.maigo.music.core.database.search.SearchSql

/** What a search hit is: one of the three indexed tables. */
enum class SearchKind(val value: String) {
    TRACK("track"),
    ALBUM("album"),
    ARTIST("artist")
}

/** One search result. [rank] is lower for better matches (exact, then name prefix, then `bm25`). */
data class SearchHit(val kind: SearchKind, val id: String, val rank: Double)

/** Name of an existing table, mapped by column name. */
data class SearchTableRow(val name: String)

/** Raw row of the search statement, mapped by column name. */
data class SearchHitRow(val kind: String, val id: String, val rank: Double)

/**
 * FTS5 trigram search over tracks, albums and artists of one server. The FTS tables exist only on a database
 * opened with `SearchIndexCallback`. A trigram query reads only the kinds whose FTS5 table exists, so one failed
 * setup does not hide the other kinds; with none (a database opened without the callback) or on an SQLite error
 * [search] returns an empty list rather than an error: the index is only a cache, and an unavailable search looks
 * like a search with no result. 1 to 2 character queries read the base tables and do not need the index.
 *
 * Tests of code that calls this DAO on the JVM must fake it: Robolectric's SQLite has no FTS5.
 */
@Dao
abstract class SearchDao {
    @RawQuery
    abstract suspend fun rawTables(query: SupportSQLiteQuery): List<SearchTableRow>

    @RawQuery
    abstract suspend fun rawSearch(query: SupportSQLiteQuery): List<SearchHitRow>

    /** Best hits first, at most [limit] all kinds together. A blank query returns nothing. */
    open suspend fun search(serverId: String, rawQuery: String, limit: Int): List<SearchHit> =
        run(SearchQueryBuilder.build(serverId, rawQuery, limit, healthyKinds()))

    /** Best hits first, at most the [limits] of each kind, so a kind with many good matches hides no other. */
    open suspend fun search(serverId: String, rawQuery: String, limits: SearchLimits): List<SearchHit> =
        run(SearchQueryBuilder.build(serverId, rawQuery, limits, healthyKinds()))

    private suspend fun run(built: SearchSql?): List<SearchHit> {
        val rows = if (built == null) {
            emptyList()
        } else {
            try {
                rawSearch(SimpleSQLiteQuery(built.sql, built.args.toTypedArray()))
            } catch (_: SQLiteException) {
                emptyList()
            }
        }
        return rows.mapNotNull { row ->
            val kind = SearchKind.entries.firstOrNull { it.value == row.kind }
            kind?.let { SearchHit(it, row.id, row.rank) }
        }
    }

    /** The kinds whose FTS5 table exists (a failed setup leaves none, or a foreign table that is not FTS5). */
    private suspend fun healthyKinds(): Set<String> {
        val names = SearchQueryBuilder.allKinds.associateBy { "${it}s_fts" }
        val query = SimpleSQLiteQuery(
            "SELECT name FROM sqlite_master WHERE type = 'table' AND name IN (${names.keys.joinToString { "?" }}) " +
                "AND sql LIKE '%USING fts5%'",
            names.keys.toTypedArray()
        )
        return try {
            rawTables(query).mapNotNull { names[it.name] }.toSet()
        } catch (_: SQLiteException) {
            emptySet()
        }
    }
}
