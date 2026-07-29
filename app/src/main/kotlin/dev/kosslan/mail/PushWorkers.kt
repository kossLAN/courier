package dev.kosslan.mail

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionStatus

@HiltWorker
internal class PushRegistrationWorker
@AssistedInject
constructor(
    @Assisted appContext: Context,
    @Assisted workerParameters: WorkerParameters,
    private val accountSessionManager: AccountSessionManager,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        val token = inputData.getString(FCM_TOKEN)?.takeIf(String::isNotBlank)
            ?: return Result.failure()
        val restored = accountSessionManager.restore()
        val results =
            if (restored is AppResult.Failure) {
                listOf(restored)
            } else {
                accountSessionManager.registerPushAccounts(token)
            }
        return pushWorkDecision(results)
    }
}

@HiltWorker
internal class PushRenewalWorker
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
                accountSessionManager.renewPushAccounts()
            }
        return pushWorkDecision(results)
    }
}

@HiltWorker
internal class NotificationFetchWorker
@AssistedInject
constructor(
    @Assisted appContext: Context,
    @Assisted workerParameters: WorkerParameters,
    private val accountSessionManager: AccountSessionManager,
    private val notificationPublisher: MailNotificationPublisher,
) : CoroutineWorker(appContext, workerParameters) {
    override suspend fun doWork(): Result {
        if (!notificationPublisher.canPublish()) {
            return Result.success()
        }
        return pushWorkDecision(fetchNotifications())
    }

    private suspend fun fetchNotifications(): List<AppResult<*>> {
        val restored = accountSessionManager.restore()
        if (restored is AppResult.Failure) {
            return listOf(restored)
        }
        val accountIds = notificationAccountIds()
        return accountIds.map { accountId ->
            when (val result = accountSessionManager.fetchNewMailNotifications(accountId)) {
                is AppResult.Success -> {
                    result.value.forEach { email ->
                        notificationPublisher.publish(accountId, email)
                    }
                    AppResult.Success(Unit)
                }

                is AppResult.Failure -> result
            }
        }
    }

    private suspend fun notificationAccountIds(): List<String> {
        inputData
            .getStringArray(PUSH_PAYLOAD_VALUES)
            .orEmpty()
            .forEach { value ->
                when (val result = accountSessionManager.accountIdForPush(value)) {
                    is AppResult.Success -> result.value?.let { return listOf(it) }
                    is AppResult.Failure -> Unit
                }
            }
        return accountSessionManager.sessions.value.values
            .filter { session -> session.status == AccountSessionStatus.CONNECTED }
            .map { session -> session.accountId }
    }
}

internal fun pushWorkDecision(results: List<AppResult<*>>): ListenableWorker.Result =
    if (results.any(AppResult<*>::isTransientFailure)) {
        ListenableWorker.Result.retry()
    } else {
        ListenableWorker.Result.success()
    }

private fun AppResult<*>.isTransientFailure(): Boolean = this is AppResult.Failure &&
    (
        error is AppError.Network ||
            error is AppError.Offline ||
            error is AppError.RateLimited
        )
