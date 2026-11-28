package party.maigo.music.core.database.search

import android.database.SQLException
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import party.maigo.music.core.common.AppLogger
import party.maigo.music.core.common.text.SearchNormalizer

/**
 * Creates and maintains the FTS5 search tables. Registered only by `DatabaseModule`: Robolectric's SQLite has no
 * FTS5, so JVM Room tests never run it, and the tables are neither in a migration nor in the Room schema.
 *
 * Each `*_fts` table is an external-content index (`content='tracks'`, ...) over the `*_norm` columns, with the
 * `trigram` tokenizer (accents are removed in Kotlin by `SearchNormalizer`). Triggers on the catalog tables keep
 * it in step with every insert, update and delete, including `@Upsert` updates (the row keeps its rowid), the
 * generation sweep and the cascade from a deleted server. The explicit-refresh alternative would need every
 * writer to remember the index, and a missed path leaves stale rows that external content cannot detect.
 *
 * On every open the tables and triggers are created if missing, and an index with no entry while its table has
 * rows is rebuilt. That covers the first open after the 1 to 2 migration and any database rebuilt after a reset.
 * The emptiness test reads the `*_fts_docsize` shadow table: counting the external-content table itself would
 * read the base table.
 *
 * Version guard: `search_index_meta` stores [INDEX_VERSION] (the normalizer version and the index layout). When
 * the stored value differs, the indexes are dropped, every `*_norm` column is recomputed from the source texts
 * and the indexes are rebuilt. A missing value (first open, or a database from before the guard) counts as different.
 *
 * The index is a cache and never takes the database down: the setup of each table runs in its own transaction,
 * and a failure (no FTS5, disk full, a foreign table named like an index) rolls that table back, drops its
 * triggers so catalog writes stay possible, logs a fixed message and leaves the open successful. A table whose
 * setup failed is retried at the next open, and `SearchDao.search` returns no hit while it is missing.
 */
@Suppress("TooManyFunctions") // one callback, one small SQL step per function
class SearchIndexCallback(private val logger: AppLogger) : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
        val stale = storedVersion(db) != INDEX_VERSION
        val allDone = SEARCH_TABLES.map { table -> setUpTable(db, table, stale) }.all { it }
        if (allDone) storeVersion(db)
    }

    private fun setUpTable(db: SupportSQLiteDatabase, table: SearchTable, stale: Boolean): Boolean {
        val failed = !runCatchingSql {
            db.beginTransaction()
            try {
                if (stale) {
                    dropIndex(db, table)
                    refillNorms(db, table)
                }
                createIndex(db, table)
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        if (failed) {
            logger.error(TAG, "Search index setup failed for ${table.name}")
            // a stale index must not survive without its triggers: dropping it makes the next open rebuild it
            runCatchingSql {
                db.beginTransaction()
                try {
                    dropIndex(db, table)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }
        return !failed
    }

    /** Runs [block]; false when it threw an SQL error (any other error still propagates). */
    private inline fun runCatchingSql(block: () -> Unit): Boolean = try {
        block()
        true
    } catch (_: SQLException) {
        false
    }

    private fun createIndex(db: SupportSQLiteDatabase, table: SearchTable) {
        val fts = "${table.name}_fts"
        val columns = table.columns.joinToString(", ")
        db.execSQL(
            "CREATE VIRTUAL TABLE IF NOT EXISTS $fts USING fts5($columns, " +
                "content='${table.name}', content_rowid='rowid', tokenize='trigram')"
        )
        if (!isFts5Table(db, fts)) throw SQLException("$fts is not an FTS5 table")
        val newValues = table.columns.joinToString(", ") { "new.$it" }
        val oldValues = table.columns.joinToString(", ") { "old.$it" }
        db.execSQL(
            "CREATE TRIGGER IF NOT EXISTS ${fts}_ai AFTER INSERT ON ${table.name} BEGIN " +
                "INSERT INTO $fts(rowid, $columns) VALUES (new.rowid, $newValues); END"
        )
        db.execSQL(
            "CREATE TRIGGER IF NOT EXISTS ${fts}_ad AFTER DELETE ON ${table.name} BEGIN " +
                "INSERT INTO $fts($fts, rowid, $columns) VALUES ('delete', old.rowid, $oldValues); END"
        )
        val changed = table.columns.joinToString(" OR ") { "old.$it IS NOT new.$it" }
        db.execSQL(
            "CREATE TRIGGER IF NOT EXISTS ${fts}_au AFTER UPDATE OF $columns ON ${table.name} WHEN $changed BEGIN " +
                "INSERT INTO $fts($fts, rowid, $columns) VALUES ('delete', old.rowid, $oldValues); " +
                "INSERT INTO $fts(rowid, $columns) VALUES (new.rowid, $newValues); END"
        )
        if (!hasRows(db, "${fts}_docsize") && hasRows(db, table.name)) {
            db.execSQL("INSERT INTO $fts($fts) VALUES ('rebuild')")
        }
    }

    private fun isFts5Table(db: SupportSQLiteDatabase, name: String): Boolean =
        db.query("SELECT sql FROM sqlite_master WHERE type = 'table' AND name = ?", arrayOf(name)).use {
            it.moveToFirst() && it.getString(0).orEmpty().contains("USING fts5", ignoreCase = true)
        }

    private fun dropTriggers(db: SupportSQLiteDatabase, table: SearchTable) {
        val fts = "${table.name}_fts"
        listOf("ai", "ad", "au").forEach { db.execSQL("DROP TRIGGER IF EXISTS ${fts}_$it") }
    }

    private fun dropIndex(db: SupportSQLiteDatabase, table: SearchTable) {
        dropTriggers(db, table)
        if (isFts5Table(db, "${table.name}_fts")) db.execSQL("DROP TABLE ${table.name}_fts")
    }

    /** Recomputes the `*_norm` columns of [table] from their source texts, 500 rows at a time, one statement. */
    private fun refillNorms(db: SupportSQLiteDatabase, table: SearchTable) {
        val sources = table.columns.map { it.removeSuffix("_norm") }
        val set = table.columns.joinToString(", ") { "$it = ?" }
        db.compileStatement("UPDATE ${table.name} SET $set WHERE rowid = ?").use { update ->
            var lastRowId = -1L
            while (true) {
                val batch = readSourceBatch(db, table, sources, lastRowId)
                if (batch.isEmpty()) return
                batch.forEach { (rowId, texts) ->
                    update.clearBindings()
                    texts.forEachIndexed { index, text ->
                        update.bindString(index + 1, SearchNormalizer.normalize(text))
                    }
                    update.bindLong(texts.size + 1, rowId)
                    update.executeUpdateDelete()
                }
                lastRowId = batch.last().first
            }
        }
    }

    private fun readSourceBatch(
        db: SupportSQLiteDatabase,
        table: SearchTable,
        sources: List<String>,
        afterRowId: Long
    ): List<Pair<Long, List<String>>> {
        val batch = mutableListOf<Pair<Long, List<String>>>()
        db.query(
            "SELECT rowid, ${sources.joinToString(", ")} FROM ${table.name} WHERE rowid > ? ORDER BY rowid LIMIT ?",
            arrayOf<Any>(afterRowId, NORM_BATCH)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                batch += cursor.getLong(0) to sources.indices.map { cursor.getString(it + 1).orEmpty() }
            }
        }
        return batch
    }

    private fun hasRows(db: SupportSQLiteDatabase, table: String): Boolean =
        db.query("SELECT EXISTS(SELECT 1 FROM $table)").use { it.moveToFirst() && it.getInt(0) == 1 }

    private fun storedVersion(db: SupportSQLiteDatabase): Int? {
        var version: Int? = null
        runCatchingSql {
            db.execSQL("CREATE TABLE IF NOT EXISTS search_index_meta (version INTEGER NOT NULL)")
            db.query("SELECT version FROM search_index_meta LIMIT 1").use {
                if (it.moveToFirst()) version = it.getInt(0)
            }
        }
        return version
    }

    private fun storeVersion(db: SupportSQLiteDatabase) {
        runCatchingSql {
            db.execSQL("DELETE FROM search_index_meta")
            db.execSQL("INSERT INTO search_index_meta(version) VALUES (?)", arrayOf<Any>(INDEX_VERSION))
        }
    }

    private class SearchTable(val name: String, val columns: List<String>)

    private companion object {
        const val TAG = "SearchIndex"
        const val INDEX_LAYOUT_VERSION = 1
        const val INDEX_VERSION = SearchNormalizer.VERSION * 1000 + INDEX_LAYOUT_VERSION
        const val NORM_BATCH = 500

        val SEARCH_TABLES = listOf(
            SearchTable("tracks", listOf("title_norm", "display_artist_norm")),
            SearchTable("albums", listOf("name_norm", "display_artist_norm")),
            SearchTable("artists", listOf("name_norm"))
        )
    }
}
