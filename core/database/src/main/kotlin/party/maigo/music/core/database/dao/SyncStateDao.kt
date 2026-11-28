package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import party.maigo.music.core.database.entity.SyncStateEntity

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE server_id = :serverId")
    suspend fun get(serverId: String): SyncStateEntity?

    @Upsert
    suspend fun upsert(state: SyncStateEntity)
}
