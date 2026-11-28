package party.maigo.music.fakes

import kotlinx.coroutines.CompletableDeferred
import party.maigo.music.core.common.AppResult
import party.maigo.music.core.data.reset.AppDataResetter

class FakeAppDataResetter : AppDataResetter {
    var result: AppResult<Unit> = AppResult.Success(Unit)

    /** When set, [reset] suspends until it completes. */
    var gate: CompletableDeferred<Unit>? = null

    var resets = 0
        private set

    override suspend fun reset(): AppResult<Unit> {
        resets++
        gate?.await()
        return result
    }
}
