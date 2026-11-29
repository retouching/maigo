package party.maigo.music.core.designsystem.component

/** Favorite state of an album, a track or a playlist as the heart shows it. */
enum class MaigoFavoriteState {
    /** Not a favorite: outlined heart. */
    None,

    /** Favorite: filled `primary` heart. */
    Favorite,

    /** Favorite the server has not received yet: gray filled heart with a clock badge. */
    Pending
}
