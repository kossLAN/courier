package dev.kosslan.mail.core.data.outbox

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.common.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal sealed interface EmailMutation {
    val emailId: String

    data class Keywords(override val emailId: String, val keywords: Set<String>) : EmailMutation

    data class Mailboxes(override val emailId: String, val mailboxIds: Set<String>) : EmailMutation

    data class Destroy(override val emailId: String) : EmailMutation
}

internal data class OutboxEntry(
    val id: String,
    val operation: EmailMutation,
    val createdAtEpochMillis: Long,
    val attempts: Int = 0,
    val lastError: String? = null,
)

internal fun interface MutationRemote {
    suspend fun apply(operation: EmailMutation): AppResult<Unit>
}

internal interface OutboxStorage {
    suspend fun read(): List<OutboxEntry>

    suspend fun replace(entries: List<OutboxEntry>)
}

internal fun interface Connectivity {
    fun isOnline(): Boolean

    fun observeOnline(): Flow<Boolean> = flowOf(isOnline())
}

internal enum class MutationDelivery {
    IMMEDIATE,
    QUEUED,
}

internal data class OutboxFlushResult(val skipped: Boolean)

internal class EmailOutbox(
    private val storage: OutboxStorage,
    private val remote: MutationRemote,
    private val connectivity: Connectivity,
    private val clock: Clock,
    private val idFactory: () -> String,
    private val onQueued: () -> Unit = {},
) {
    private val mutationMutex = Mutex()
    private val flushMutex = Mutex()
    private val coalescer = OutboxCoalescer(clock, idFactory)

    suspend fun enqueue(operation: EmailMutation) {
        mutationMutex.withLock {
            val entries = storage.read()
            storage.replace(coalescer.coalesce(entries, operation))
        }
        onQueued()
    }

    suspend fun applyOrQueue(
        operation: EmailMutation,
        onlineRun: (suspend () -> AppResult<Unit>)? = null,
    ): AppResult<MutationDelivery> {
        val hasPending =
            mutationMutex.withLock {
                storage.read().any { it.operation.emailId == operation.emailId }
            }
        val immediateResult =
            if (connectivity.isOnline() && !hasPending) {
                onlineRun?.invoke() ?: remote.apply(operation)
            } else {
                null
            }
        return when (immediateResult) {
            is AppResult.Success -> AppResult.Success(MutationDelivery.IMMEDIATE)

            is AppResult.Failure ->
                if (immediateResult.error.isTransient()) {
                    enqueue(operation)
                    AppResult.Success(MutationDelivery.QUEUED)
                } else {
                    immediateResult
                }

            null -> {
                enqueue(operation)
                AppResult.Success(MutationDelivery.QUEUED)
            }
        }
    }

    suspend fun flush(): OutboxFlushResult = if (!flushMutex.tryLock()) {
        OutboxFlushResult(skipped = true)
    } else {
        try {
            flushLocked()
        } finally {
            flushMutex.unlock()
        }
    }

    private suspend fun flushLocked(): OutboxFlushResult {
        if (!connectivity.isOnline()) {
            return OutboxFlushResult(skipped = true)
        }
        val ordered =
            mutationMutex.withLock {
                storage.read().sortedBy(OutboxEntry::createdAtEpochMillis)
            }
        val iterator = ordered.iterator()
        var shouldStop = false
        while (!shouldStop && iterator.hasNext()) {
            val snapshot = iterator.next()
            shouldStop =
                if (!connectivity.isOnline()) {
                    true
                } else {
                    find(snapshot.id)?.let { entry -> flushEntry(entry) } ?: false
                }
        }
        return OutboxFlushResult(skipped = false)
    }

    private suspend fun flushEntry(entry: OutboxEntry): Boolean =
        when (val result = remote.apply(entry.operation)) {
            is AppResult.Success -> {
                remove(entry.id)
                false
            }

            is AppResult.Failure -> {
                val transient = result.error.isTransient()
                recordFailure(entry, result.error, incrementAttempts = !transient)
                transient
            }
        }

    private suspend fun find(id: String): OutboxEntry? =
        mutationMutex.withLock { storage.read().firstOrNull { it.id == id } }

    private suspend fun remove(id: String) {
        mutationMutex.withLock {
            storage.replace(storage.read().filterNot { it.id == id })
        }
    }

    private suspend fun recordFailure(
        entry: OutboxEntry,
        error: AppError,
        incrementAttempts: Boolean,
    ) {
        mutationMutex.withLock {
            val entries = storage.read()
            val live = entries.firstOrNull { it.id == entry.id } ?: return@withLock
            val attempts = live.attempts + if (incrementAttempts) 1 else 0
            if (attempts >= MAX_ATTEMPTS) {
                storage.replace(entries.filterNot { it.id == live.id })
            } else {
                storage.replace(
                    entries.map { current ->
                        if (current.id == live.id) {
                            current.copy(attempts = attempts, lastError = error.toString())
                        } else {
                            current
                        }
                    },
                )
            }
        }
    }
}

private class OutboxCoalescer(private val clock: Clock, private val idFactory: () -> String) {
    fun coalesce(entries: List<OutboxEntry>, operation: EmailMutation): List<OutboxEntry> {
        val forEmail = entries.filter { it.operation.emailId == operation.emailId }
        return when {
            operation !is EmailMutation.Destroy &&
                forEmail.any { it.operation is EmailMutation.Destroy } -> entries

            operation is EmailMutation.Destroy ->
                entries.filterNot { it.operation.emailId == operation.emailId } +
                    operation.newEntry()

            else -> replaceMatchingOperation(entries, operation)
        }
    }

    private fun replaceMatchingOperation(
        entries: List<OutboxEntry>,
        operation: EmailMutation,
    ): List<OutboxEntry> {
        val matchingIndex =
            entries.indexOfFirst { entry ->
                entry.operation.emailId == operation.emailId &&
                    entry.operation::class == operation::class
            }
        if (matchingIndex < 0) {
            return entries + operation.newEntry()
        }
        return entries.toMutableList().also { updated ->
            val replaced = updated[matchingIndex]
            updated[matchingIndex] =
                OutboxEntry(
                    id = idFactory(),
                    operation = operation,
                    createdAtEpochMillis = replaced.createdAtEpochMillis,
                )
        }
    }

    private fun EmailMutation.newEntry(): OutboxEntry = OutboxEntry(
        id = idFactory(),
        operation = this,
        createdAtEpochMillis = clock.nowEpochMillis(),
    )
}

private fun AppError.isTransient(): Boolean =
    this is AppError.Network || this is AppError.Offline || this is AppError.RateLimited

private const val MAX_ATTEMPTS = 5
