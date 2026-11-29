package party.maigo.music.core.data.favorites

import party.maigo.music.core.database.entity.StarKind
import party.maigo.music.core.model.favorites.FavoriteKind
import party.maigo.music.core.network.StarKind as RemoteStarKind

/** The `outbox.kind` value of this kind. */
internal fun FavoriteKind.stored(): String = when (this) {
    FavoriteKind.Track -> StarKind.TRACK
    FavoriteKind.Album -> StarKind.ALBUM
    FavoriteKind.Artist -> StarKind.ARTIST
}

/** What `star` / `unstar` target for an `outbox.kind` value; null for a value no version wrote. */
internal fun remoteKindOf(stored: String): RemoteStarKind? = when (stored) {
    StarKind.TRACK -> RemoteStarKind.Song
    StarKind.ALBUM -> RemoteStarKind.Album
    StarKind.ARTIST -> RemoteStarKind.Artist
    else -> null
}
