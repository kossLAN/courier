package dev.kosslan.mail.core.data.cache

import android.database.sqlite.SQLiteException
import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import dev.kosslan.mail.core.database.AccountMailStore
import dev.kosslan.mail.core.database.AccountMailStoreFactory
import dev.kosslan.mail.core.datastore.AccountRegistryStorage
import dev.kosslan.mail.core.datastore.AppSettingsStorage
import dev.kosslan.mail.core.model.OfflineCacheSettings
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.flow.first

/** Enforces per-account offline-cache age and size limits across Room and disk blobs. */
public class CacheEvictor
@Inject
internal constructor(
    private val accountRegistry: AccountRegistryStorage,
    private val settingsStorage: AppSettingsStorage,
    private val storeFactory: AccountMailStoreFactory,
    private val blobCache: BlobCache,
    private val clock: Clock,
) {
    /** Evicts expired and least-recently-used cache entries for every persisted account. */
    public suspend fun evict(): AppResult<Unit> = try {
        val accounts = accountRegistry.state.first().accounts
        val settings = settingsStorage.settings.first()
        accounts.forEach { account ->
            evictAccount(account.id, settings.effectiveFor(account.id).offlineCache)
        }
        AppResult.Success(Unit)
    } catch (error: IOException) {
        AppResult.Failure(AppError.Storage(error.message))
    } catch (error: SQLiteException) {
        AppResult.Failure(AppError.Storage(error.message))
    }

    private suspend fun evictAccount(accountId: String, settings: OfflineCacheSettings) {
        val store = storeFactory.open(accountId)
        try {
            val bodyEntries =
                store.emailBodyCacheEntries().map { body ->
                    CacheEntry.Body(
                        emailId = body.emailId,
                        sizeBytes = body.sizeBytes,
                        lastAccessedAtEpochMillis = body.lastAccessedAtEpochMillis,
                    )
                }
            val blobEntries = blobCache.entries(accountId).map(CacheEntry::Blob)
            CacheEvictionPlanner
                .plan(bodyEntries + blobEntries, settings, clock.nowEpochMillis())
                .forEach { entry -> delete(store, entry) }
        } finally {
            store.close()
        }
    }

    private suspend fun delete(store: AccountMailStore, entry: CacheEntry) {
        when (entry) {
            is CacheEntry.Body -> store.deleteEmailBody(entry.emailId)
            is CacheEntry.Blob -> blobCache.delete(entry.entry)
        }
    }
}

internal sealed interface CacheEntry {
    val sizeBytes: Long
    val lastAccessedAtEpochMillis: Long

    data class Body(
        val emailId: String,
        override val sizeBytes: Long,
        override val lastAccessedAtEpochMillis: Long,
    ) : CacheEntry

    data class Blob(val entry: CachedBlobEntry) : CacheEntry {
        override val sizeBytes: Long = entry.sizeBytes
        override val lastAccessedAtEpochMillis: Long = entry.lastAccessedAtEpochMillis
    }
}

internal object CacheEvictionPlanner {
    fun plan(
        entries: List<CacheEntry>,
        settings: OfflineCacheSettings,
        nowEpochMillis: Long,
    ): List<CacheEntry> {
        if (!settings.enabled) {
            return entries
        }
        val cutoff = nowEpochMillis - settings.days.coerceAtLeast(0) * MILLIS_PER_DAY
        val expired = entries.filter { entry -> entry.lastAccessedAtEpochMillis < cutoff }
        val retained = entries.minus(expired.toSet()).toMutableList()
        var retainedBytes = retained.sumOf(CacheEntry::sizeBytes)
        val maximumBytes = settings.maxMegabytes.coerceAtLeast(0) * BYTES_PER_MEGABYTE
        val capacityEvictions = mutableListOf<CacheEntry>()
        retained
            .sortedBy(CacheEntry::lastAccessedAtEpochMillis)
            .forEach { entry ->
                if (retainedBytes > maximumBytes) {
                    capacityEvictions += entry
                    retainedBytes -= entry.sizeBytes
                }
            }
        return expired + capacityEvictions
    }
}

private const val MILLIS_PER_DAY = 86_400_000L
private const val BYTES_PER_MEGABYTE = 1_048_576L
