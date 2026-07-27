package dev.kosslan.mail.core.data.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.kosslan.mail.core.data.compose.SendWorkScheduler
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Installs the unique persistent mail-sync work required by the process. */
public class SyncWorkScheduler
@Inject
internal constructor(
    @param:ApplicationContext private val context: Context,
) : OutboxWorkScheduler,
    SendWorkScheduler {
    /** Keeps one network-constrained 15-minute account sync registered. */
    public fun schedulePeriodicSync() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_SYNC_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AccountSyncWorker>(
                PERIODIC_SYNC_MINUTES,
                TimeUnit.MINUTES,
            ).setConstraints(networkConstraints()).build(),
        )
    }

    /** Keeps one daily account-cache eviction pass registered. */
    public fun scheduleCacheEviction() {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            CACHE_EVICTION_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<CacheEvictionWorker>(
                CACHE_EVICTION_HOURS,
                TimeUnit.HOURS,
            ).build(),
        )
    }

    /** Enqueues a unique network-constrained outbox replay with exponential backoff. */
    public override fun schedule() {
        val request =
            OneTimeWorkRequestBuilder<OutboxFlushWorker>()
                .setConstraints(networkConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    OUTBOX_BACKOFF_SECONDS,
                    TimeUnit.SECONDS,
                ).build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            OUTBOX_FLUSH_WORK,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        )
    }

    override fun schedule(
        accountId: String,
        draftId: String,
        sentMailboxId: String,
        delaySeconds: Long,
    ) {
        val request =
            OneTimeWorkRequestBuilder<SendEmailWorker>()
                .setInputData(
                    workDataOf(
                        SEND_ACCOUNT_ID to accountId,
                        SEND_DRAFT_ID to draftId,
                        SEND_MAILBOX_ID to sentMailboxId,
                    ),
                ).setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                .setConstraints(networkConstraints())
                .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            sendWorkName(draftId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    override fun cancel(draftId: String) {
        WorkManager.getInstance(context).cancelUniqueWork(sendWorkName(draftId))
    }
}

internal fun interface OutboxWorkScheduler {
    fun schedule()
}

private fun networkConstraints(): Constraints =
    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

internal const val PERIODIC_SYNC_WORK: String = "periodic-account-sync"
internal const val CACHE_EVICTION_WORK: String = "cache-eviction"
internal const val OUTBOX_FLUSH_WORK: String = "outbox-flush"
internal const val SEND_ACCOUNT_ID: String = "send-account-id"
internal const val SEND_DRAFT_ID: String = "send-draft-id"
internal const val SEND_MAILBOX_ID: String = "send-mailbox-id"

private fun sendWorkName(draftId: String): String = "send-email-$draftId"

private const val PERIODIC_SYNC_MINUTES: Long = 15
private const val CACHE_EVICTION_HOURS: Long = 24
private const val OUTBOX_BACKOFF_SECONDS: Long = 30
