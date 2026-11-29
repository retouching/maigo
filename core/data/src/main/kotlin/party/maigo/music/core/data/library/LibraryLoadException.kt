package party.maigo.music.core.data.library

import party.maigo.music.core.model.DomainError

/**
 * Why a library list could not load more from the server, as the `LoadState.Error` of its pager. [error] holds no
 * name, id or address, and neither does the message.
 */
class LibraryLoadException(val error: DomainError) : Exception() {
    override val message: String get() = "Library load failed (${error::class.java.simpleName})"
}
