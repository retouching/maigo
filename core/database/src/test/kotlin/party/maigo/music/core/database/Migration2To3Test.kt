package party.maigo.music.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.database.migrations.MIGRATION_1_2
import party.maigo.music.core.database.migrations.MIGRATION_2_3

@RunWith(RobolectricTestRunner::class)
class Migration2To3Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MaigoDatabase::class.java
    )

    private val newTables = listOf("pins", "outbox", "recent_searches", "page_fetches", "page_entries")

    private fun SupportSQLiteDatabase.strings(sql: String): List<String> = query(sql).use { cursor ->
        generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
    }

    private fun SupportSQLiteDatabase.count(table: String): Int = query("SELECT COUNT(*) FROM $table").use {
        it.moveToFirst()
        it.getInt(0)
    }

    private fun seedVersion2(): Long {
        var trackRowId = 0L
        helper.createDatabase(DB, 2).apply {
            execSQL(
                "INSERT INTO servers (id, type, name, server_type, server_version, api_version, open_subsonic, " +
                    "created_at) VALUES ('s1', 'OPEN_SUBSONIC', 'Home', 'navidrome', '0.58.0', '1.16.1', 1, 5)"
            )
            execSQL(
                "INSERT INTO artists (server_id, id, name, name_norm, album_count, starred_at, roles, fetched_at) " +
                    "VALUES ('s1', 'ar1', 'Invented Artist', 'invented artist', 1, 7, 'albumartist', 3)"
            )
            execSQL(
                "INSERT INTO albums (server_id, id, name, name_norm, display_artist, display_artist_norm, " +
                    "song_count, duration_ms, play_count, is_compilation, fetched_at) " +
                    "VALUES ('s1', 'al1', 'Invented Album', 'invented album', 'Invented Artist', 'invented artist', " +
                    "1, 1000, 2, 0, 3)"
            )
            execSQL(
                "INSERT INTO tracks (server_id, id, album_id, title, title_norm, display_artist, " +
                    "display_artist_norm, duration_ms, play_count, starred_at, fetched_at) " +
                    "VALUES ('s1', 't1', 'al1', 'Invented Track', 'invented track', 'Invented Artist', " +
                    "'invented artist', 1000, 4, 9, 3)"
            )
            execSQL("INSERT INTO genres (server_id, id) VALUES ('s1', 'Jazz')")
            execSQL("INSERT INTO album_genres (server_id, owner_id, genre_id) VALUES ('s1', 'al1', 'Jazz')")
            execSQL(
                "INSERT INTO playlists (server_id, id, name, is_public, song_count, duration_ms, fetched_at) " +
                    "VALUES ('s1', 'p1', 'Invented Playlist', 0, 1, 1000, 3)"
            )
            execSQL(
                "INSERT INTO playlist_tracks (server_id, playlist_id, position, track_id) VALUES ('s1', 'p1', 0, 't1')"
            )
            execSQL("INSERT INTO home_lists (server_id, list, fetched_at) VALUES ('s1', 'recent', 3)")
            execSQL(
                "INSERT INTO home_list_entries (server_id, list, position, album_id) " +
                    "VALUES ('s1', 'recent', 0, 'al1')"
            )
            execSQL("INSERT INTO home_lists (server_id, list, fetched_at) VALUES ('s1', 'frequent', 3)")
            execSQL(
                "INSERT INTO home_list_entries (server_id, list, position, album_id) " +
                    "VALUES ('s1', 'frequent', 0, 'al1')"
            )
            // Stands for a search index trigger: the migration must not recreate the indexed tables.
            execSQL("CREATE TRIGGER tracks_probe_au AFTER UPDATE ON tracks BEGIN SELECT 1; END")
            trackRowId = query("SELECT rowid FROM tracks WHERE id = 't1'").use {
                it.moveToFirst()
                it.getLong(0)
            }
            close()
        }
        return trackRowId
    }

    @Test
    fun `version 2 data survives and the schema matches version 3`() {
        val trackRowId = seedVersion2()

        val db = helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_2_3)

        assertEquals(listOf("Home"), db.strings("SELECT name FROM servers"))
        assertEquals(listOf("Invented Artist"), db.strings("SELECT name FROM artists"))
        assertEquals(listOf("Invented Album"), db.strings("SELECT name FROM albums"))
        assertEquals(listOf("Invented Track|9"), db.strings("SELECT title || '|' || starred_at FROM tracks"))
        assertEquals(listOf("Invented Playlist"), db.strings("SELECT name FROM playlists"))
        assertEquals(listOf("t1"), db.strings("SELECT track_id FROM playlist_tracks"))
        assertEquals(listOf("al1"), db.strings("SELECT album_id FROM home_list_entries"))
        assertEquals(listOf("Jazz"), db.strings("SELECT genre_id FROM album_genres"))
        assertEquals(listOf("$trackRowId"), db.strings("SELECT rowid FROM tracks WHERE id = 't1'"))
        db.close()
    }

    @Test
    fun `the most played home list of the old home is deleted and the others stay`() {
        seedVersion2()

        val db = helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_2_3)

        assertEquals(listOf("recent"), db.strings("SELECT list FROM home_lists"))
        assertEquals(listOf("recent"), db.strings("SELECT list FROM home_list_entries"))
        db.close()
    }

    @Test
    fun `the new tables are empty and genres count zero`() {
        seedVersion2()

        val db = helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_2_3)

        newTables.forEach { assertEquals("$it is not empty", 0, db.count(it)) }
        assertEquals(listOf("Jazz|0|0"), db.strings("SELECT id || '|' || album_count || '|' || song_count FROM genres"))
        db.close()
    }

    @Test
    fun `the indexed tables are not recreated`() {
        seedVersion2()

        val db = helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_2_3)

        assertTrue("tracks_probe_au" in db.strings("SELECT name FROM sqlite_master WHERE type = 'trigger'"))
        db.close()
    }

    @Test
    fun `the new tables have their sort and join indexes`() {
        helper.createDatabase(DB, 2).close()

        val db = helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_2_3)

        val indexes = db.strings("SELECT name FROM sqlite_master WHERE type = 'index'").toSet()
        listOf(
            "index_pins_server_id_pinned_at",
            "index_outbox_server_id_created_at",
            "index_recent_searches_server_id_searched_at",
            "index_page_entries_server_id_page_key_item_id",
            "index_artists_server_id_name_norm_id",
            "index_albums_server_id_name_norm_id",
            "index_albums_server_id_created_at_id",
            "index_albums_server_id_year_name_norm_id",
            "index_tracks_server_id_title_norm_id",
            "index_tracks_server_id_created_at_id",
            "index_tracks_server_id_year_title_norm_id"
        ).forEach { assertTrue("missing $it", it in indexes) }
        // Prefixes of the sort indexes: dropped, so an upsert does not update both.
        listOf(
            "index_artists_server_id_name_norm",
            "index_albums_server_id_name_norm",
            "index_albums_server_id_created_at",
            "index_tracks_server_id_title_norm",
            "index_tracks_server_id_created_at"
        ).forEach { assertFalse("still there: $it", it in indexes) }
        db.close()
    }

    @Test
    fun `every new table cascades from its server`() {
        helper.createDatabase(DB, 2).close()

        val db = helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_2_3)

        newTables.forEach { table ->
            val keys = db.query("PRAGMA foreign_key_list($table)").use { cursor ->
                generateSequence {
                    if (cursor.moveToNext()) {
                        cursor.getString(cursor.getColumnIndexOrThrow("table")) to
                            cursor.getString(cursor.getColumnIndexOrThrow("on_delete"))
                    } else {
                        null
                    }
                }.toList()
            }
            assertEquals("$table foreign keys", listOf("servers" to "CASCADE"), keys)
        }
        db.close()
    }

    @Test
    fun `a version 1 database reaches version 3`() {
        helper.createDatabase(DB, 1).close()

        helper.runMigrationsAndValidate(DB, 3, true, MIGRATION_1_2, MIGRATION_2_3).close()
    }

    private companion object {
        const val DB = "migration-2-3-test.db"
    }
}
