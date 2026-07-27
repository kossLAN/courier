package dev.kosslan.mail

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject

internal class PushWorkScheduler
@Inject
constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun scheduleNotification(payloadValues: Collection<String>) {
        val request =
            OneTimeWorkRequestBuilder<NotificationFetchWorker>()
                .setInputData(workDataOf(PUSH_PAYLOAD_VALUES to payloadValues.toTypedArray()))
                .setConstraints(networkConstraints())
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            NOTIFICATION_FETCH_WORK,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }

    fun scheduleRegistration(fcmToken: String) {
        val request =
            OneTimeWorkRequestBuilder<PushRegistrationWorker>()
                .setInputData(workDataOf(FCM_TOKEN to fcmToken))
                .setConstraints(networkConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    PUSH_BACKOFF_SECONDS,
                    TimeUnit.SECONDS,
                ).build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            PUSH_REGISTRATION_WORK,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }

    fun scheduleRenewal() {
        val request =
            PeriodicWorkRequestBuilder<PushRenewalWorker>(
                PUSH_RENEWAL_DAYS,
                TimeUnit.DAYS,
            ).setConstraints(networkConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    PUSH_BACKOFF_SECONDS,
                    TimeUnit.SECONDS,
                ).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PUSH_RENEWAL_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request,
        )
    }
}

private fun networkConstraints(): Constraints =
    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

internal const val PUSH_PAYLOAD_VALUES = "push-payload-values"
internal const val FCM_TOKEN = "fcm-token"
private const val NOTIFICATION_FETCH_WORK = "notification-fetch"
private const val PUSH_REGISTRATION_WORK = "push-registration"
private const val PUSH_RENEWAL_WORK = "push-renewal"
private const val PUSH_RENEWAL_DAYS = 7L
private const val PUSH_BACKOFF_SECONDS = 30L
