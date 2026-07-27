package dev.kosslan.mail.core.data.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.cache.CacheEvictor
import dev.kosslan.mail.core.data.compose.ComposeRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager

/** Periodically restores account sessions and converges all readable mail caches. */
@HiltWorker
public class AccountSyncWorker
@AssistedInject
constructor(
    @Assisted appContext: Context,
    @Assisted workerParameters: WorkerParameters,
    private val accountSessionManager: AccountSessionManager,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val restored = accountSessionManager.restore()
        val results =
            if (restored is AppResult.Failure) {
                listOf(restored)
            } else {
                accountSessionManager.syncConnected().values.toList()
            }
        return backgroundWorkDecision(results).toWorkerResult()
    }
}

/** Replays durable account outboxes after Android's network constraint is satisfied. */
@HiltWorker
public class OutboxFlushWorker
@AssistedInject
constructor(
    @Assisted appContext: Context,
    @Assisted workerParameters: WorkerParameters,
    private val accountSessionManager: AccountSessionManager,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val restored = accountSessionManager.restore()
        val results =
            if (restored is AppResult.Failure) {
                listOf(restored)
            } else {
                accountSessionManager.flushPendingMutations().values.toList()
            }
        return backgroundWorkDecision(results).toWorkerResult()
    }
}

/** Periodically enforces configured body and blob cache retention limits. */
@HiltWorker
public class CacheEvictionWorker
@AssistedInject
constructor(
    @Assisted appContext: Context,
    @Assisted workerParameters: WorkerParameters,
    private val cacheEvictor: CacheEvictor,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result = when (cacheEvictor.evict()) {
        is AppResult.Success -> Result.success()
        is AppResult.Failure -> Result.retry()
    }
}

/** Sends one durable draft after its configured undo-send delay. */
@HiltWorker
public class SendEmailWorker
@AssistedInject
constructor(
    @Assisted appContext: Context,
    @Assisted workerParameters: WorkerParameters,
    private val accountSessionManager: AccountSessionManager,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val accountId = inputData.getString(SEND_ACCOUNT_ID)
        val draftId = inputData.getString(SEND_DRAFT_ID)
        val sentMailboxId = inputData.getString(SEND_MAILBOX_ID)
        if (accountId == null || draftId == null || sentMailboxId == null) {
            return Result.failure()
        }
        accountSessionManager.restore()
        val drafts = accountSessionManager.composeRepositories(accountId)?.drafts
        return when {
            // Session restore can fail transiently; only give up after backoff runs out.
            drafts == null && runAttemptCount < MAX_SEND_ATTEMPTS -> Result.retry()

            drafts == null -> Result.failure()

            else -> send(drafts, draftId, sentMailboxId)
        }
    }

    private suspend fun send(
        drafts: ComposeRepository,
        draftId: String,
        sentMailboxId: String,
    ): Result {
        val result = drafts.sendPendingDraft(draftId, sentMailboxId)
        return when {
            result is AppResult.Success -> Result.success()

            result.isTransientFailure() && runAttemptCount < MAX_SEND_ATTEMPTS -> Result.retry()

            else -> {
                // Return the message to Drafts so a rejected send stays visible and editable.
                drafts.cancelUndoSend(draftId)
                Result.failure()
            }
        }
    }
}

private const val MAX_SEND_ATTEMPTS = 5

internal enum class BackgroundWorkDecision {
    SUCCESS,
    RETRY,
}

internal fun backgroundWorkDecision(results: List<AppResult<Unit>>): BackgroundWorkDecision =
    if (results.any(AppResult<Unit>::isTransientFailure)) {
        BackgroundWorkDecision.RETRY
    } else {
        BackgroundWorkDecision.SUCCESS
    }

private fun AppResult<*>.isTransientFailure(): Boolean = this is AppResult.Failure &&
    (
        error is AppError.Network ||
            error is AppError.Offline ||
            error is AppError.RateLimited
        )

private fun BackgroundWorkDecision.toWorkerResult(): ListenableWorker.Result = when (this) {
    BackgroundWorkDecision.SUCCESS -> ListenableWorker.Result.success()
    BackgroundWorkDecision.RETRY -> ListenableWorker.Result.retry()
}
