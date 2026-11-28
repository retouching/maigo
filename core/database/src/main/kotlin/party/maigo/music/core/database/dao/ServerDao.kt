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

    /** Fails with a constraint error when [entity]'s id already exists. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(entity: ServerEntity)
}
