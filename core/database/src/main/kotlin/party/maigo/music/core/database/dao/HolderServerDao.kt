package party.maigo.music.core.database.dao

import kotlinx.coroutines.flow.Flow
import party.maigo.music.core.database.MaigoDatabaseHolder
import party.maigo.music.core.database.entity.ServerEntity
import party.maigo.music.core.database.observe

/**
 * [ServerDao] bound to whatever database [holder] currently holds. Flows restart on the holder's generation,
 * so a collector running during a reset reads the rebuilt database afterwards.
 */
class HolderServerDao(private val holder: MaigoDatabaseHolder) : ServerDao {
    override fun observeFirst(): Flow<ServerEntity?> = holder.observe { it.serverDao().observeFirst() }

    override suspend fun firstId(): String? = holder.database.serverDao().firstId()

    override suspend fun insert(entity: ServerEntity) = holder.database.serverDao().insert(entity)

    override suspend fun delete(id: String) = holder.database.serverDao().delete(id)

    override suspend fun exists(id: String): Boolean = holder.database.serverDao().exists(id)
}
