package party.maigo.music.core.database

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Canary: Robolectric's native SQLite has no FTS5, so the search index is created only by the production
 * database callback and its queries are tested on device (`Fts5SupportTest`, search tests in androidTest).
 * If this test starts failing, Robolectric gained FTS5 and those tests can move to the JVM.
 */
@RunWith(RobolectricTestRunner::class)
class Fts5SupportRobolectricTest {
    private lateinit var db: SQLiteDatabase

    @Before
    fun setUp() {
        db = SQLiteDatabase.create(null)
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun fts5IsNotCompiledIn() {
        val error = assertThrows(SQLiteException::class.java) {
            db.execSQL("CREATE VIRTUAL TABLE t USING fts5(x, tokenize='trigram remove_diacritics 1')")
        }
        assertTrue(error.message, error.message.orEmpty().contains("no such module: fts5"))
    }
}
