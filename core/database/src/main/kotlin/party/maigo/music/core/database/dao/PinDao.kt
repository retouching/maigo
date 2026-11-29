package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.entity.PinEntity

/** The local pins of the library, by server. `kind` is a `PinKind` value. */
@Dao
interface PinDao {
    /** The pins of [serverId], latest pinned first. */
    @Query("SELECT * FROM pins WHERE server_id = :serverId ORDER BY pinned_at DESC, kind, remote_id")
    fun observePins(serverId: String): Flow<List<PinEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM pins WHERE server_id = :serverId AND kind = :kind AND remote_id = :id)")
    fun isPinned(serverId: String, kind: String, id: String): Flow<Boolean>

    /** Pins [entity], or replaces the copy and the time of a pin that exists. */
    @Upsert
    suspend fun pin(entity: PinEntity)

    @Query("DELETE FROM pins WHERE server_id = :serverId AND kind = :kind AND remote_id = :id")
    suspend fun unpin(serverId: String, kind: String, id: String)
}
