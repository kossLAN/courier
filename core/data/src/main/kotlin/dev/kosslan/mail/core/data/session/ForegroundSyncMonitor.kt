package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.jmap.JmapException
import dev.kosslan.mail.core.jmap.MailStateTokens
import dev.kosslan.mail.core.jmap.StateChange
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class ForegroundSyncMonitor(
    private val scope: CoroutineScope,
    private val foreground: Flow<Boolean>,
    private val stateChanges: () -> Flow<StateChange>,
    private val stateTokens: suspend () -> AppResult<MailStateTokens>,
    private val sync: suspend () -> AppResult<Unit>,
    private val pollIntervalMillis: Long = DEFAULT_FOREGROUND_POLL_MILLIS,
) {
    private val syncMutex = Mutex()
    private var lastTokens: MailStateTokens? = null

    fun start(): Job = scope.launch {
        foreground.distinctUntilChanged().collectLatest { isForeground ->
            if (isForeground) {
                observeWhileForeground()
            }
        }
    }

    private suspend fun observeWhileForeground(): Unit = coroutineScope {
        launch { observeStateChanges() }
        launch { pollStateTokens() }
    }

    private suspend fun observeStateChanges() {
        try {
            stateChanges().collect { change ->
                if (change.changed.values.any(Map<String, String>::isNotEmpty)) {
                    syncFromEvent()
                }
            }
        } catch (error: JmapException) {
            FOREGROUND_SYNC_LOGGER.log(Level.FINE, "JMAP state observation stopped", error)
        }
    }

    private suspend fun pollStateTokens() {
        while (currentCoroutineContext().isActive) {
            when (val current = stateTokens()) {
                is AppResult.Success -> compareAndSync(current.value)

                is AppResult.Failure ->
                    FOREGROUND_SYNC_LOGGER.log(
                        Level.FINE,
                        "JMAP state-token poll failed: ${current.error}",
                    )
            }
            delay(pollIntervalMillis)
        }
    }

    private suspend fun compareAndSync(current: MailStateTokens) {
        syncMutex.withLock {
            val previous = lastTokens
            if (previous == null) {
                lastTokens = current
            } else if (current != previous && sync() is AppResult.Success) {
                lastTokens = current
            }
        }
    }

    private suspend fun syncFromEvent() {
        syncMutex.withLock {
            if (sync() is AppResult.Success) {
                val refreshed = stateTokens()
                if (refreshed is AppResult.Success) {
                    lastTokens = refreshed.value
                }
            }
        }
    }
}

internal const val DEFAULT_FOREGROUND_POLL_MILLIS: Long = 5_000L

private val FOREGROUND_SYNC_LOGGER: Logger =
    Logger.getLogger(ForegroundSyncMonitor::class.java.name)
