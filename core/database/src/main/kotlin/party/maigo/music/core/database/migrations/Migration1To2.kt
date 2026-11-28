package party.maigo.music.core.database.migrations

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

private val STATEMENTS = listOf(
    """
        CREATE TABLE IF NOT EXISTS artists (
            server_id TEXT NOT NULL,
            id TEXT NOT NULL,
            name TEXT NOT NULL,
            name_norm TEXT NOT NULL,
            sort_name TEXT,
            album_count INTEGER NOT NULL,
            starred_at INTEGER,
            cover_art_id TEXT,
            music_brainz_id TEXT,
            roles TEXT NOT NULL,
            sync_generation INTEGER NOT NULL,
            PRIMARY KEY(server_id, id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_artists_server_id_sync_generation ON artists (server_id, sync_generation)",
    "CREATE INDEX IF NOT EXISTS index_artists_server_id_name_norm ON artists (server_id, name_norm)",
    "CREATE INDEX IF NOT EXISTS index_artists_server_id_starred_at ON artists (server_id, starred_at)",
    """
        CREATE TABLE IF NOT EXISTS albums (
            server_id TEXT NOT NULL,
            id TEXT NOT NULL,
            name TEXT NOT NULL,
            name_norm TEXT NOT NULL,
            sort_name TEXT,
            display_artist TEXT NOT NULL,
            display_artist_norm TEXT NOT NULL,
            year INTEGER,
            genre TEXT,
            song_count INTEGER NOT NULL,
            duration_ms INTEGER NOT NULL,
            play_count INTEGER NOT NULL,
            played_at INTEGER,
            created_at INTEGER,
            starred_at INTEGER,
            cover_art_id TEXT,
            music_brainz_id TEXT,
            is_compilation INTEGER NOT NULL,
            sync_generation INTEGER NOT NULL,
            PRIMARY KEY(server_id, id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_sync_generation ON albums (server_id, sync_generation)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_name_norm ON albums (server_id, name_norm)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_starred_at ON albums (server_id, starred_at)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_created_at ON albums (server_id, created_at)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_played_at ON albums (server_id, played_at)",
    "CREATE INDEX IF NOT EXISTS index_albums_server_id_play_count ON albums (server_id, play_count)",
    """
        CREATE TABLE IF NOT EXISTS tracks (
            server_id TEXT NOT NULL,
            id TEXT NOT NULL,
            album_id TEXT,
            title TEXT NOT NULL,
            title_norm TEXT NOT NULL,
            sort_title TEXT,
            display_artist TEXT NOT NULL,
            display_artist_norm TEXT NOT NULL,
            track_number INTEGER,
            disc_number INTEGER,
            year INTEGER,
            genre TEXT,
            duration_ms INTEGER NOT NULL,
            bit_rate INTEGER,
            suffix TEXT,
            content_type TEXT,
            size_bytes INTEGER,
            play_count INTEGER NOT NULL,
            played_at INTEGER,
            starred_at INTEGER,
            cover_art_id TEXT,
            replay_gain_track_db REAL,
            replay_gain_album_db REAL,
            replay_gain_track_peak REAL,
            replay_gain_album_peak REAL,
            music_brainz_id TEXT,
            created_at INTEGER,
            sync_generation INTEGER NOT NULL,
            PRIMARY KEY(server_id, id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_sync_generation ON tracks (server_id, sync_generation)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_album_id ON tracks (server_id, album_id)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_title_norm ON tracks (server_id, title_norm)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_starred_at ON tracks (server_id, starred_at)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_created_at ON tracks (server_id, created_at)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_played_at ON tracks (server_id, played_at)",
    "CREATE INDEX IF NOT EXISTS index_tracks_server_id_play_count ON tracks (server_id, play_count)",
    """
        CREATE TABLE IF NOT EXISTS track_artists (
            server_id TEXT NOT NULL,
            owner_id TEXT NOT NULL,
            artist_id TEXT NOT NULL,
            role TEXT NOT NULL,
            position INTEGER NOT NULL,
            PRIMARY KEY(server_id, owner_id, role, position),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_track_artists_server_id_artist_id ON track_artists (server_id, artist_id)",
    """
        CREATE TABLE IF NOT EXISTS album_artists (
            server_id TEXT NOT NULL,
            owner_id TEXT NOT NULL,
            artist_id TEXT NOT NULL,
            role TEXT NOT NULL,
            position INTEGER NOT NULL,
            PRIMARY KEY(server_id, owner_id, role, position),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_album_artists_server_id_artist_id ON album_artists (server_id, artist_id)",
    """
        CREATE TABLE IF NOT EXISTS genres (
            server_id TEXT NOT NULL,
            id TEXT NOT NULL,
            sync_generation INTEGER NOT NULL,
            PRIMARY KEY(server_id, id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_genres_server_id_sync_generation ON genres (server_id, sync_generation)",
    """
        CREATE TABLE IF NOT EXISTS track_genres (
            server_id TEXT NOT NULL,
            owner_id TEXT NOT NULL,
            genre_id TEXT NOT NULL,
            PRIMARY KEY(server_id, owner_id, genre_id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_track_genres_server_id_genre_id ON track_genres (server_id, genre_id)",
    """
        CREATE TABLE IF NOT EXISTS album_genres (
            server_id TEXT NOT NULL,
            owner_id TEXT NOT NULL,
            genre_id TEXT NOT NULL,
            PRIMARY KEY(server_id, owner_id, genre_id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_album_genres_server_id_genre_id ON album_genres (server_id, genre_id)",
    """
        CREATE TABLE IF NOT EXISTS playlists (
            server_id TEXT NOT NULL,
            id TEXT NOT NULL,
            name TEXT NOT NULL,
            owner_name TEXT,
            is_public INTEGER NOT NULL,
            song_count INTEGER NOT NULL,
            duration_ms INTEGER NOT NULL,
            changed_at INTEGER,
            cover_art_id TEXT,
            PRIMARY KEY(server_id, id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    """
        CREATE TABLE IF NOT EXISTS playlist_tracks (
            server_id TEXT NOT NULL,
            playlist_id TEXT NOT NULL,
            position INTEGER NOT NULL,
            track_id TEXT NOT NULL,
            PRIMARY KEY(server_id, playlist_id, position),
            FOREIGN KEY(server_id, playlist_id) REFERENCES playlists(server_id, id) ON UPDATE NO ACTION ON DELETE CASCADE,
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent(),
    "CREATE INDEX IF NOT EXISTS index_playlist_tracks_server_id_track_id ON playlist_tracks (server_id, track_id)",
    """
        CREATE TABLE IF NOT EXISTS sync_state (
            server_id TEXT NOT NULL,
            last_full_sync_at INTEGER,
            last_scan INTEGER,
            server_version TEXT,
            extensions_hash TEXT,
            full_sync_generation INTEGER NOT NULL,
            album_fallback INTEGER NOT NULL,
            full_sync_complete INTEGER NOT NULL,
            PRIMARY KEY(server_id),
            FOREIGN KEY(server_id) REFERENCES servers(id) ON UPDATE NO ACTION ON DELETE CASCADE
        )
    """.trimIndent()
)

/**
 * Adds the library catalog: artists, albums, tracks, their artist and genre links, playlists and the per-server
 * sync state. The statements match the exported `2.json` schema. FTS5 search tables are not part of the Room
 * schema: a production database callback creates them on open.
 */
val MIGRATION_1_2: Migration = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        STATEMENTS.forEach(db::execSQL)
    }
}
