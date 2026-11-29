package party.maigo.music.core.database.dao

/**
 * SQL shared by every DAO that writes `starred_at` from server data. Each statement sets the star of the rows of one
 * kind that have a pending `outbox` line to the wanted state: the line's `created_at` when starred, null otherwise.
 * A write runs the three at the end of its transaction (`applyPendingStars`), so a refresh never undoes a pending
 * favorite.
 *
 * Correlated subqueries rather than `UPDATE ... FROM`, which SQLite only has since 3.33.
 */
internal object PendingStars {
    const val TRACKS =
        "UPDATE tracks SET starred_at = (" +
            "SELECT CASE WHEN o.starred THEN o.created_at ELSE NULL END FROM outbox AS o " +
            "WHERE o.server_id = tracks.server_id AND o.kind = 'track' AND o.remote_id = tracks.id) " +
            "WHERE server_id = :serverId AND id IN (" +
            "SELECT remote_id FROM outbox WHERE server_id = :serverId AND kind = 'track')"

    const val ALBUMS =
        "UPDATE albums SET starred_at = (" +
            "SELECT CASE WHEN o.starred THEN o.created_at ELSE NULL END FROM outbox AS o " +
            "WHERE o.server_id = albums.server_id AND o.kind = 'album' AND o.remote_id = albums.id) " +
            "WHERE server_id = :serverId AND id IN (" +
            "SELECT remote_id FROM outbox WHERE server_id = :serverId AND kind = 'album')"

    const val ARTISTS =
        "UPDATE artists SET starred_at = (" +
            "SELECT CASE WHEN o.starred THEN o.created_at ELSE NULL END FROM outbox AS o " +
            "WHERE o.server_id = artists.server_id AND o.kind = 'artist' AND o.remote_id = artists.id) " +
            "WHERE server_id = :serverId AND id IN (" +
            "SELECT remote_id FROM outbox WHERE server_id = :serverId AND kind = 'artist')"
}
