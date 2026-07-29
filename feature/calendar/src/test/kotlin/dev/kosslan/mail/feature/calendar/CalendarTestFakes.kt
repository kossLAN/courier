package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.data.auth.AccountCredentials
import dev.kosslan.mail.core.data.calendar.CalendarRepository
import dev.kosslan.mail.core.data.mail.MailRepository
import dev.kosslan.mail.core.data.session.AccountSessionManager
import dev.kosslan.mail.core.data.session.AccountSessionState
import dev.kosslan.mail.core.data.settings.SettingsRepository
import dev.kosslan.mail.core.model.AccountSettingsOverrides
import dev.kosslan.mail.core.model.AccountSummary
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.core.model.EmailSummary
import dev.kosslan.mail.core.model.RecurrenceEditScope
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

internal class FakeCalendarRepository(
    private val refreshResult: AppResult<Unit> = AppResult.Success(Unit),
) : CalendarRepository {
    val calendars = MutableStateFlow<List<Calendar>>(emptyList())
    val events = MutableStateFlow<List<CalendarEvent>>(emptyList())
    var observeEventsCalls = 0
    var lastRange: CalendarRange? = null
    var lastVisibleCalendars: Set<CalendarKey> = emptySet()
    var createdDraft: CalendarEventDraft? = null
    var updatedEvent: CalendarEvent? = null
    var updatedDraft: CalendarEventDraft? = null
    var updatedScope: RecurrenceEditScope? = null
    var deletedEvent: CalendarEvent? = null
    var deletedScope: RecurrenceEditScope? = null
    var rsvpParticipantId: String? = null
    var importedBytes: ByteArray? = null
    var importedCalendar: CalendarKey? = null

    override fun observeCalendars(): Flow<List<Calendar>> = calendars

    override fun observeEvents(
        range: CalendarRange,
        visibleCalendars: Set<CalendarKey>,
    ): Flow<List<CalendarEvent>> {
        observeEventsCalls += 1
        lastRange = range
        lastVisibleCalendars = visibleCalendars
        return events
    }

    override suspend fun refresh(): AppResult<Unit> = refreshResult

    override suspend fun createEvent(draft: CalendarEventDraft): AppResult<CalendarEvent> {
        createdDraft = draft
        val start = draft.start.toInstant(ZoneOffset.UTC)
        return AppResult.Success(
            CalendarEvent(
                key = CalendarEventKey(
                    draft.calendar.localAccountId,
                    draft.calendar.accountId,
                    "created",
                ),
                serverId = "created",
                uid = "created",
                calendarKeys = setOf(draft.calendar),
                title = draft.title,
                localStart = draft.start,
                startInstant = start,
                endInstant = start.plusSeconds(draft.durationMinutes * 60),
                type = draft.type,
            ),
        )
    }

    override suspend fun updateEvent(
        event: CalendarEvent,
        draft: CalendarEventDraft,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> {
        updatedEvent = event
        updatedDraft = draft
        updatedScope = scope
        return AppResult.Success(Unit)
    }

    override suspend fun deleteEvent(
        event: CalendarEvent,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> {
        deletedEvent = event
        deletedScope = scope
        return AppResult.Success(Unit)
    }

    override suspend fun rsvp(
        event: CalendarEvent,
        participantId: String,
        status: CalendarParticipationStatus,
    ): AppResult<Unit> {
        rsvpParticipantId = participantId
        return AppResult.Success(Unit)
    }

    override suspend fun importIcs(bytes: ByteArray, calendar: CalendarKey): AppResult<Int> {
        importedBytes = bytes
        importedCalendar = calendar
        return AppResult.Success(1)
    }
}

internal class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    val settings = MutableStateFlow(initial)

    override fun observeGlobal(): Flow<AppSettings> = settings

    override fun observe(accountId: String): Flow<AppSettings> =
        settings.map { it.effectiveFor(accountId) }

    override suspend fun update(transform: (AppSettings) -> AppSettings): AppResult<Unit> {
        settings.value = transform(settings.value)
        return AppResult.Success(Unit)
    }

    override suspend fun updateAccount(
        accountId: String,
        transform: (AccountSettingsOverrides) -> AccountSettingsOverrides,
    ): AppResult<Unit> {
        val current = settings.value
        val overrides =
            transform(current.accountOverrides[accountId] ?: AccountSettingsOverrides())
        settings.value =
            current.copy(accountOverrides = current.accountOverrides + (accountId to overrides))
        return AppResult.Success(Unit)
    }
}

internal class FakeCalendarSessionManager(private val calendarRepository: CalendarRepository) :
    AccountSessionManager {
    override val sessions: StateFlow<Map<String, AccountSessionState>> =
        MutableStateFlow(emptyMap())

    override suspend fun connect(credentials: AccountCredentials): AppResult<AccountSummary> =
        error("Not used")

    override suspend fun restore(): AppResult<Unit> = error("Not used")

    override suspend fun remove(accountId: String): AppResult<Unit> = error("Not used")

    override fun mailRepository(accountId: String): MailRepository? = null

    override fun calendarRepository(accountId: String): CalendarRepository = calendarRepository

    override fun unifiedCalendarRepository(): CalendarRepository = calendarRepository

    override suspend fun sync(accountId: String): AppResult<Unit> = AppResult.Success(Unit)

    override suspend fun syncConnected(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun flushPendingMutations(): Map<String, AppResult<Unit>> = emptyMap()

    override suspend fun registerPushAccounts(
        fcmToken: String,
        relayBaseUrl: String,
    ): List<AppResult<Unit>> = emptyList()

    override suspend fun renewPushAccounts(): List<AppResult<Unit>> = emptyList()

    override suspend fun accountIdForPush(deviceClientId: String): AppResult<String?> =
        AppResult.Success(null)

    override suspend fun fetchNewMailNotifications(
        accountId: String,
    ): AppResult<List<EmailSummary>> = AppResult.Success(emptyList())

    override fun closeAll() = Unit
}
