package dev.kosslan.mail.core.data.session

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.jmap.MailStateTokens
import dev.kosslan.mail.core.jmap.StateChange
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundSyncMonitorTest {
    @Test
    fun `should not open state observation while backgrounded`() = runTest {
        val foreground = MutableStateFlow(false)
        var eventSubscriptions = 0
        var tokenRequests = 0
        ForegroundSyncMonitor(
            scope = backgroundScope,
            foreground = foreground,
            stateChanges = {
                eventSubscriptions += 1
                emptyFlow()
            },
            stateTokens = {
                tokenRequests += 1
                AppResult.Success(MailStateTokens("mailbox-1", "email-1"))
            },
            sync = { AppResult.Success(Unit) },
        ).start()

        runCurrent()
        advanceTimeBy(DEFAULT_FOREGROUND_POLL_MILLIS * 2)
        runCurrent()

        assertEquals(0, eventSubscriptions)
        assertEquals(0, tokenRequests)
    }

    @Test
    fun `should sync a foreground state change and refresh its baseline`() = runTest {
        val foreground = MutableStateFlow(false)
        val events = MutableSharedFlow<StateChange>()
        var tokenRequests = 0
        var syncs = 0
        ForegroundSyncMonitor(
            scope = backgroundScope,
            foreground = foreground,
            stateChanges = { events },
            stateTokens = {
                tokenRequests += 1
                AppResult.Success(MailStateTokens("mailbox-$tokenRequests", "email-$tokenRequests"))
            },
            sync = {
                syncs += 1
                AppResult.Success(Unit)
            },
        ).start()
        foreground.value = true
        runCurrent()

        events.emit(StateChange(mapOf("acc-1" to mapOf("Email" to "email-2"))))
        runCurrent()

        assertEquals(1, syncs)
        assertEquals(2, tokenRequests)
    }

    @Test
    fun `should poll every five seconds and sync when tokens change`() = runTest {
        val foreground = MutableStateFlow(true)
        var tokens = MailStateTokens("mailbox-1", "email-1")
        var syncs = 0
        ForegroundSyncMonitor(
            scope = backgroundScope,
            foreground = foreground,
            stateChanges = { emptyFlow() },
            stateTokens = { AppResult.Success(tokens) },
            sync = {
                syncs += 1
                AppResult.Success(Unit)
            },
        ).start()
        runCurrent()

        tokens = MailStateTokens("mailbox-2", "email-2")
        advanceTimeBy(DEFAULT_FOREGROUND_POLL_MILLIS)
        runCurrent()

        assertEquals(1, syncs)
    }
}
