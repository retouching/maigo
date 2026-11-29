package party.maigo.music.core.designsystem.component

/**
 * What the connectivity banner shows. [Hidden] collapses it. [NoConnection] and [ServerUnreachable] are the two grey
 * states; [BackOnline] and [ServerBackOnline] are the green step that names the state that ended.
 */
enum class MaigoConnectivityState { Hidden, NoConnection, ServerUnreachable, BackOnline, ServerBackOnline }
