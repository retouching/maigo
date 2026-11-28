package party.maigo.music.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import party.maigo.music.core.model.DomainError

class AppResultTest {
    @Test
    fun `map transforms a success`() {
        val result: AppResult<Int> = AppResult.Success(2)

        assertEquals(AppResult.Success(4), result.map { it * 2 })
    }

    @Test
    fun `map keeps a failure untouched`() {
        val result: AppResult<Int> = AppResult.Failure(DomainError.Timeout)

        assertEquals(AppResult.Failure(DomainError.Timeout), result.map { it * 2 })
    }

    @Test
    fun `flatMap chains successes and short-circuits failures`() {
        val ok: AppResult<Int> = AppResult.Success(2)
        val ko: AppResult<Int> = AppResult.Failure(DomainError.Unreachable)

        assertEquals(AppResult.Success("2"), ok.flatMap { AppResult.Success(it.toString()) })
        assertEquals(
            AppResult.Failure(DomainError.InvalidUrl),
            ok.flatMap<Int, String> { AppResult.Failure(DomainError.InvalidUrl) }
        )
        assertEquals(
            AppResult.Failure(DomainError.Unreachable),
            ko.flatMap { AppResult.Success(it.toString()) }
        )
    }

    @Test
    fun `callbacks fire only for the matching branch and return the receiver`() {
        val ok: AppResult<Int> = AppResult.Success(1)
        val ko: AppResult<Int> = AppResult.Failure(DomainError.UntrustedCertificate)
        val seen = mutableListOf<String>()

        val sameOk = ok.onSuccess { seen += "ok$it" }.onFailure { seen += "ko" }
        val sameKo = ko.onSuccess { seen += "ok" }.onFailure { seen += "ko$it" }

        assertEquals(listOf("ok1", "koUntrustedCertificate"), seen)
        assertEquals(ok, sameOk)
        assertEquals(ko, sameKo)
    }
}
