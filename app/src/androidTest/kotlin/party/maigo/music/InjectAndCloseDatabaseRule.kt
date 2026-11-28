package party.maigo.music

import dagger.hilt.android.testing.HiltAndroidRule
import org.junit.rules.ExternalResource
import party.maigo.music.core.database.MaigoDatabaseHolder

/**
 * Injects the test class, then closes the in-memory database when the test ends so it does not outlive it.
 * Place it right inside [HiltAndroidRule] and outside the Compose rule, so the activity is gone first.
 */
class InjectAndCloseDatabaseRule(private val hiltRule: HiltAndroidRule, private val holder: () -> MaigoDatabaseHolder) :
    ExternalResource() {
    override fun before() {
        hiltRule.inject()
    }

    override fun after() {
        holder().close()
    }
}
