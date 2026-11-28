package party.maigo.music.core.database

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import party.maigo.music.core.database.migrations.MIGRATION_1_2

@RunWith(RobolectricTestRunner::class)
class Migration1To2Test {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        MaigoDatabase::class.java
    )

    private val v2Tables = listOf(
        "artists", "albums", "tracks", "track_artists", "album_artists", "genres",
        "track_genres", "album_genres", "playlists", "playlist_tracks", "home_lists", "home_list_entries"
    )

    @Test
    fun `a version 1 server survives and the version 2 tables exist`() {
        helper.createDatabase(DB, 1).apply {
            execSQL(
                "INSERT INTO servers (id, type, name, server_type, server_version, api_version, open_subsonic, " +
                    "created_at) VALUES ('s1', 'OPEN_SUBSONIC', 'Home', 'navidrome', '0.58.0', '1.16.1', 1, 5)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(DB, 2, true, MIGRATION_1_2)

        db.query("SELECT id, name, created_at FROM servers").use {
            assertTrue(it.moveToFirst())
            assertEquals("s1", it.getString(0))
            assertEquals("Home", it.getString(1))
            assertEquals(5L, it.getLong(2))
        }
        val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toSet()
        }
        assertTrue(tables.containsAll(v2Tables))
        db.close()
    }

    @Test
    fun `the migration creates the search and sort indexes`() {
        helper.createDatabase(DB, 1).close()
        val db = helper.runMigrationsAndValidate(DB, 2, true, MIGRATION_1_2)
        val indexes = db.query("SELECT name FROM sqlite_master WHERE type = 'index'").use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toSet()
        }
        listOf(
            "index_tracks_server_id_title_norm",
            "index_albums_server_id_name_norm",
            "index_artists_server_id_name_norm",
            "index_home_list_entries_server_id_album_id",
            "index_tracks_server_id_played_at",
            "index_albums_server_id_play_count",
            "index_albums_server_id_created_at",
            "index_tracks_server_id_starred_at",
            "index_albums_server_id_starred_at",
            "index_artists_server_id_starred_at"
        ).forEach { assertTrue("missing $it", it in indexes) }
        db.close()
    }

    @Test
    fun `no table keeps a sync generation and the sync state is gone`() {
        helper.createDatabase(DB, 1).close()
        val db = helper.runMigrationsAndValidate(DB, 2, true, MIGRATION_1_2)
        val tables = db.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor.getString(0) else null }.toList()
        }
        assertTrue("sync_state" !in tables)
        listOf("artists", "albums", "tracks", "genres", "playlists").forEach { table ->
            val columns = db.query("PRAGMA table_info($table)").use { cursor ->
                generateSequence { if (cursor.moveToNext()) cursor.getString(1) else null }.toList()
            }
            assertTrue("$table lacks fetched_at", (table == "genres") != ("fetched_at" in columns))
            assertTrue("$table keeps sync_generation", "sync_generation" !in columns)
        }
        db.close()
    }

    private companion object {
        const val DB = "migration-test.db"
    }
}
