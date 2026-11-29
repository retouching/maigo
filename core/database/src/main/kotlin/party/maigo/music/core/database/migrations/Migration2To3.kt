package party.maigo.music.core.database.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private val STATEMENTS = listOf(
    "ALTER TABLE genres ADD COLUMN album_count INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE genres ADD COLUMN song_count INTEGER NOT NULL DEFAULT 0",
    """
        CREATE TABLE IF NOT EXISTS pins (
            server_id TEXT NOT NULL,
            kind TEXT NOT NULL,
            remote_id TEXT NOT NULL,
            name TEXT NOT NULL,
            subtitle TEXT,
            cover_art_id TEXT,
            pinned_at INTEGER NOT NULL,
            PRIMARY KEY(server_id, kind, remote_id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_pins_server_id_pinned_at ON pins (server_id, pinned_at)",
    """
        CREATE TABLE IF NOT EXISTS outbox (
            server_id TEXT NOT NULL,
            kind TEXT NOT NULL,
            remote_id TEXT NOT NULL,
            starred INTEGER NOT NULL,
            previous_starred_at INTEGER,
            created_at INTEGER NOT NULL,
            PRIMARY KEY(server_id, kind, remote_id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_outbox_server_id_created_at ON outbox (server_id, created_at)",
    """
        CREATE TABLE IF NOT EXISTS recent_searches (
            server_id TEXT NOT NULL,
            query_norm TEXT NOT NULL,
            query TEXT NOT NULL,
            searched_at INTEGER NOT NULL,
            PRIMARY KEY(server_id, query_norm),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_recent_searches_server_id_searched_at " +
        "ON recent_searches (server_id, searched_at)",
    """
        CREATE TABLE IF NOT EXISTS page_fetches (
            server_id TEXT NOT NULL,
            page_key TEXT NOT NULL,
            fetched_at INTEGER NOT NULL,
            next_offset INTEGER NOT NULL,
            end_reached INTEGER NOT NULL,
            PRIMARY KEY(server_id, page_key),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    """
        CREATE TABLE IF NOT EXISTS page_entries (
            server_id TEXT NOT NULL,
            page_key TEXT NOT NULL,
            position INTEGER NOT NULL,
            item_id TEXT NOT NULL,
            PRIMARY KEY(server_id, page_key, position),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_page_entries_server_id_page_key_item_id " +
        "ON page_entries (server_id, page_key, item_id)",
    // The library sorts, each ended by id so the index serves the whole ORDER BY. Their schema 2 prefixes go: the
    // longer index serves the same reads.
    "DROP INDEX IF EXISTS index_artists_server_id_name_norm",
    "DROP INDEX IF EXISTS index_albums_server_id_name_norm",
    "DROP INDEX IF EXISTS index_albums_server_id_created_at",
    "DROP INDEX IF EXISTS index_tracks_server_id_title_norm",
    "DROP INDEX IF EXISTS index_tracks_server_id_created_at",
    "CREATE INDEX IF NOT EXISTS index_artists_server_id_name_norm_id ON artists (server_id, name_norm, id)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_name_norm_id ON albums (server_id, name_norm, id)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_created_at_id ON albums (server_id, created_at, id)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_year_name_norm_id " +
        "ON albums (server_id ASC, year DESC, name_norm ASC, id ASC)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_title_norm_id ON tracks (server_id, title_norm, id)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_created_at_id ON tracks (server_id, created_at, id)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_year_title_norm_id " +
        "ON tracks (server_id ASC, year DESC, title_norm ASC, id ASC)",
    // The home no longer stores the most played list: its rows would stay unread until a cache clear.
    "DELETE FROM home_list_entries WHERE list = 'frequent'",
    "DELETE FROM home_lists WHERE list = 'frequent'"
)

/**
 * Adds the local pins, the favorites outbox, the recent searches, the page caches (`page_fetches`, `page_entries`)
 * the genre counts and the library sort indexes (dropping the schema 2 indexes they extend). The statements match the
 * exported `3.json` schema. Only `CREATE TABLE`, `CREATE INDEX`, `DROP INDEX` and `ALTER TABLE ... ADD COLUMN`, plus
 * the deletion of the stored `frequent` home list (data only, no schema change): `tracks`, `albums` and `artists` are
 * never recreated, so their search index triggers and rowids stay as they are.
 */
val MIGRATION_2_3: Migration = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        STATEMENTS.forEach(db::execSQL)
    }
}
