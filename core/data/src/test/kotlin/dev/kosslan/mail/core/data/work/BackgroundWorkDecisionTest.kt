package dev.kosslan.mail.core.data.work

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class BackgroundWorkDecisionTest {
    @Test
    fun `network and rate-limit failures retry persistent work`() {
        val results =
            listOf(
                AppResult.Failure(AppError.Network("offline")),
                AppResult.Failure(AppError.RateLimited(1_000)),
            )

        assertEquals(BackgroundWorkDecision.RETRY, backgroundWorkDecision(results))
    }

    @Test
    fun `successful and permanent account results complete persistent work`() {
        val results =
            listOf(
                AppResult.Success(Unit),
                AppResult.Failure(AppError.Authentication("expired")),
                AppResult.Failure(AppError.Protocol("bad response")),
            )

        assertEquals(BackgroundWorkDecision.SUCCESS, backgroundWorkDecision(results))
    }
}
