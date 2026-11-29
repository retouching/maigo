package party.maigo.music.core.data.pins

import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.common.Clock
import party.maigo.music.core.common.DispatcherProvider
import party.maigo.music.core.database.dao.PinDao
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.entity.PinKind as StoredPinKind
import party.maigo.music.core.database.toStorageError
import party.maigo.music.core.model.home.CoverArt
import party.maigo.music.core.model.library.Pin
import party.maigo.music.core.model.library.PinKind

class DefaultPinsRepository @Inject constructor(
    private val dao: PinDao,
    private val clock: Clock,
    private val dispatchers: DispatcherProvider
) : PinsRepository {
    /** Reading the pin and writing its opposite is not atomic in the DAO, so toggles go one at a time. */
    private val toggleLock = Mutex()

    override fun observePins(serverId: String): Flow<List<Pin>> = dao.observePins(serverId)
        .map { rows -> rows.mapNotNull { it.toModel() } }
        .distinctUntilChanged()
        .flowOn(dispatchers.io)

    override fun observeIsPinned(serverId: String, kind: PinKind, id: String): Flow<Boolean> =
        dao.isPinned(serverId, kind.stored(), id)
            .distinctUntilChanged()
            .flowOn(dispatchers.io)

    @Suppress("LongParameterList")
    override suspend fun toggle(
        serverId: String,
        kind: PinKind,
        id: String,
        name: String,
        subtitle: String?,
        coverArtId: String?
    ): AppResult<Unit> = try {
        toggleLock.withLock {
            withContext(dispatchers.io) {
                if (dao.isPinned(serverId, kind.stored(), id).first()) {
                    dao.unpin(serverId, kind.stored(), id)
                } else {
                    dao.pin(PinEntity(serverId, kind.stored(), id, name, subtitle, coverArtId, clock.nowEpochMillis()))
                }
            }
        }
        AppResult.Success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (@Suppress("TooGenericExceptionCaught") e: Exception) {
        AppResult.Failure(e.toStorageError())
    }
}

private fun PinKind.stored(): String = when (this) {
    PinKind.Album -> StoredPinKind.ALBUM
    PinKind.Artist -> StoredPinKind.ARTIST
    PinKind.Playlist -> StoredPinKind.PLAYLIST
}

/** Null for a `kind` value no version wrote. */
private fun PinEntity.toModel(): Pin? {
    val pinKind = when (kind) {
        StoredPinKind.ALBUM -> PinKind.Album
        StoredPinKind.ARTIST -> PinKind.Artist
        StoredPinKind.PLAYLIST -> PinKind.Playlist
        else -> return null
    }
    return Pin(pinKind, remoteId, name, subtitle, coverArtId?.let { CoverArt(serverId, it) })
}
