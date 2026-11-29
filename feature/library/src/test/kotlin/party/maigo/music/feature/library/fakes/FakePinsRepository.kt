package party.maigo.music.feature.library.fakes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.pins.PinsRepository
import party.maigo.music.core.model.library.Pin
import party.maigo.music.core.model.library.PinKind

/** Pins the test sets; the library tab only reads them (the menu pins through `ItemActions`). */
class FakePinsRepository : PinsRepository {
    val pins = MutableStateFlow<List<Pin>>(emptyList())

    override fun observePins(serverId: String): Flow<List<Pin>> = pins

    override fun observeIsPinned(serverId: String, kind: PinKind, id: String): Flow<Boolean> =
        pins.map { list -> list.any { it.kind == kind && it.id == id } }

    override suspend fun toggle(
        serverId: String,
        kind: PinKind,
        id: String,
        name: String,
        subtitle: String?,
        coverArtId: String?
    ): AppResult<Unit> = error("not used by the library tab")
}
