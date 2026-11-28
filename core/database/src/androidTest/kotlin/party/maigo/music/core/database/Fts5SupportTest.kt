package party.maigo.music.core.database

import net.zetetic.database.sqlcipher.SQLiteDatabase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class Fts5SupportTest {
    private lateinit var db: SQLiteDatabase

    @Before
    fun setUp() {
        System.loadLibrary("sqlcipher")
        val key = ByteArray(32) { 1 }
        db = SQLiteDatabase.openDatabase(":memory:", key, null, SQLiteDatabase.CREATE_IF_NECESSARY, null, null)
        db.execSQL("CREATE VIRTUAL TABLE t USING fts5(x, tokenize='trigram remove_diacritics 1')")
    }

    @After
    fun tearDown() = db.close()

    private fun match(query: String): List<String> {
        val args = arrayOf("\"$query\"")
        return db.rawQuery("SELECT x FROM t WHERE t MATCH ?", args).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }
    }

    @Test
    fun sqlcipherBundlesTheExpectedSqlite() {
        val version = db.rawQuery("SELECT sqlite_version()", emptyArray()).use {
            it.moveToFirst()
            it.getString(0)
        }
        assertEquals("3.54.1", version)
    }

    @Test
    fun aKatakanaFragmentFindsTheFullTitle() {
        db.execSQL("INSERT INTO t(x) VALUES ('孤独サイコ')")
        assertEquals(listOf("孤独サイコ"), match("サイコ"))
    }

    @Test
    fun anUnaccentedQueryFindsAnAccentedName() {
        db.execSQL("INSERT INTO t(x) VALUES ('Beyoncé')")
        assertEquals(listOf("Beyoncé"), match("beyonce"))
    }
}
