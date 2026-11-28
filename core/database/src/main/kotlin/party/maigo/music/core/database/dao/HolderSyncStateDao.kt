package party.maigo.music.core.database.dao

import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.SyncStateEntity

/** [SyncStateDao] bound to whatever database [holder] currently holds. */
class HolderSyncStateDao(private val holder: MaigoDatabaseHolder) : SyncStateDao {
    override suspend fun get(serverId: String): SyncStateEntity? = holder.database.syncStateDao().get(serverId)

    override suspend fun upsert(state: SyncStateEntity) = holder.database.syncStateDao().upsert(state)
}
