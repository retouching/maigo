package party.maigo.music.core.database.dao

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.PinEntity
import party.maigo.music.core.database.observe

/** [PinDao] bound to whatever database [holder] currently holds. Flows restart on its generation. */
class HolderPinDao(private val holder: MaigoDatabaseHolder) : PinDao {
    override fun observePins(serverId: String): Flow<List<PinEntity>> =
        holder.observe { it.pinDao().observePins(serverId) }

    override fun isPinned(serverId: String, kind: String, id: String): Flow<Boolean> =
        holder.observe { it.pinDao().isPinned(serverId, kind, id) }

    override suspend fun pin(entity: PinEntity) = holder.database.pinDao().pin(entity)

    override suspend fun unpin(serverId: String, kind: String, id: String) =
        holder.database.pinDao().unpin(serverId, kind, id)
}
