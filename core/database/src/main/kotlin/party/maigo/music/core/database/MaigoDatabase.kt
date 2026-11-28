package party.maigo.music.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import party.maigo.music.core.database.dao.ServerDao
import party.maigo.music.core.database.entity.ServerEntity

@Database(entities = [ServerEntity::class], version = 1, exportSchema = true)
abstract class MaigoDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao

    companion object {
        const val FILE_NAME = "maigo.db"
    }
}
