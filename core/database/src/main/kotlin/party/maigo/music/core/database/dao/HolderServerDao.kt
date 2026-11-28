package party.maigo.music.core.database.dao

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.ServerEntity

/**
 * [ServerDao] bound to whatever database [holder] currently holds. Flows restart on the holder's generation,
 * so a collector running during a reset reads the rebuilt database afterwards.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HolderServerDao(private val holder: MaigoDatabaseHolder) : ServerDao {
    override fun observeFirst(): Flow<ServerEntity?> =
        holder.generation.flatMapLatest { holder.database.serverDao().observeFirst() }

    override suspend fun insert(entity: ServerEntity) = holder.database.serverDao().insert(entity)
}
