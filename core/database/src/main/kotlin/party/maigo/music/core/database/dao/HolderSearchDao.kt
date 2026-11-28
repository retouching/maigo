package party.maigo.music.core.database.dao

import androidx.sqlite.db.SupportSQLiteQuery
import party.maigo.music.core.database.MaigoDatabaseHolder

/** [SearchDao] bound to whatever database [holder] currently holds. */
class HolderSearchDao(private val holder: MaigoDatabaseHolder) : SearchDao() {
    override suspend fun rawTables(query: SupportSQLiteQuery): List<SearchTableRow> =
        holder.database.searchDao().rawTables(query)

    override suspend fun rawSearch(query: SupportSQLiteQuery): List<SearchHitRow> =
        holder.database.searchDao().rawSearch(query)
}
