package party.maigo.music.core.data.fakes

import androidx.sqlite.db.SupportSQLiteQuery
import java.util.concurrent.CopyOnWriteArrayList
import party.maigo.music.core.database.dao.SearchDao
import party.maigo.music.core.database.dao.SearchHit
import party.maigo.music.core.database.dao.SearchHitRow
import party.maigo.music.core.database.dao.SearchTableRow
import party.maigo.music.core.database.search.SearchLimits

/** [SearchDao] that answers programmed hits: Robolectric's SQLite has no FTS5. [queries] holds the server ids asked. */
class FakeSearchDao : SearchDao() {
    @Volatile
    var hits: List<SearchHit> = emptyList()

    val queries = CopyOnWriteArrayList<String>()

    override suspend fun search(serverId: String, rawQuery: String, limit: Int): List<SearchHit> {
        queries += serverId
        return hits
    }

    /** The limits of each search made with per-kind limits. */
    val limits = CopyOnWriteArrayList<SearchLimits>()

    override suspend fun search(serverId: String, rawQuery: String, limits: SearchLimits): List<SearchHit> {
        queries += serverId
        this.limits += limits
        return hits
    }

    override suspend fun rawTables(query: SupportSQLiteQuery): List<SearchTableRow> = error("not used")

    override suspend fun rawSearch(query: SupportSQLiteQuery): List<SearchHitRow> = error("not used")
}
