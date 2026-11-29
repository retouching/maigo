package party.maigo.music.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.entity.ServerEntity

@Dao
interface ServerDao {
    /** Emits the oldest configured server, or null when none exists. */
    @Query("SELECT * FROM servers ORDER BY created_at ASC, id ASC LIMIT 1")
    fun observeFirst(): Flow<ServerEntity?>

    /** The id of the server [observeFirst] emits, read once; null when none exists. */
    @Query("SELECT id FROM servers ORDER BY created_at ASC, id ASC LIMIT 1")
    suspend fun firstId(): String?

    /** Fails with a constraint error when [entity]'s id already exists. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ServerEntity)

    /** Deletes the server and, by foreign-key cascade, everything cached for it. Unknown ids change nothing. */
    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun delete(id: String)

    /** True when a server row has this id. */
    @Query("SELECT EXISTS(SELECT 1 FROM servers WHERE id = :id)")
    suspend fun exists(id: String): Boolean
}
