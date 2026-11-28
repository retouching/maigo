package party.maigo.music.startup

import party.maigo.music.core.model.DomainError

/** Why the local data cannot be opened. Each cause has its own text on the failure screen. */
enum class StartupFailure {
    KeyLost,
    Corrupted,
    Full,
    Other;

    /** A full disk is fixed by freeing space: erasing the data is never offered for it. */
    val canReset: Boolean get() = this != Full

    companion object {
        fun from(error: DomainError): StartupFailure = when (error) {
            DomainError.StorageKeyLost -> KeyLost
            DomainError.StorageCorrupted -> Corrupted
            DomainError.StorageFull -> Full
            else -> Other
        }
    }
}
