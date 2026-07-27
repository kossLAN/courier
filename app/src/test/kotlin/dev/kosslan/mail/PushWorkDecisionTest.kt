package dev.kosslan.mail

import androidx.work.ListenableWorker
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PushWorkDecisionTest {
    @Test
    fun `retries transient network failures`() {
        val result = pushWorkDecision(listOf(AppResult.Failure(AppError.Network())))

        assertEquals(ListenableWorker.Result.retry(), result)
    }

    @Test
    fun `does not retry permanent protocol failures`() {
        val result = pushWorkDecision(listOf(AppResult.Failure(AppError.Protocol())))

        assertEquals(ListenableWorker.Result.success(), result)
    }

    @Test
    fun `succeeds when every account registers`() {
        val result =
            pushWorkDecision(
                listOf(
                    AppResult.Success(Unit),
                    AppResult.Success(Unit),
                ),
            )

        assertEquals(ListenableWorker.Result.success(), result)
    }
}
