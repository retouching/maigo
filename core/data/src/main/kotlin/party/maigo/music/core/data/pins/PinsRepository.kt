package party.maigo.music.core.data.pins

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.model.library.Pin
import party.maigo.music.core.model.library.PinKind

/** The local pins of a server (Subsonic has none): nothing here goes to the network. */
interface PinsRepository {
    /** The pins of [serverId], latest pinned first. */
    fun observePins(serverId: String): Flow<List<Pin>>

    fun observeIsPinned(serverId: String, kind: PinKind, id: String): Flow<Boolean>

    /**
     * Pins the item, or unpins it when it is pinned. [name], [subtitle] and [coverArtId] are the copy kept with the
     * pin. A storage failure is the only error.
     */
    @Suppress("LongParameterList")
    suspend fun toggle(
        serverId: String,
        kind: PinKind,
        id: String,
        name: String,
        subtitle: String?,
        coverArtId: String?
    ): AppResult<Unit>
}
