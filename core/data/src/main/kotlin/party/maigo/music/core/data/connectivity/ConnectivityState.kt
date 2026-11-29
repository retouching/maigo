package party.maigo.music.core.data.connectivity

/** What the app can tell about its connection: [NoConnection] wins over [ServerUnreachable]. */
enum class ConnectivityState { Online, NoConnection, ServerUnreachable }
