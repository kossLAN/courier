package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.StoredCalendar
import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.jmap.CalendarDto
import dev.kosslan.mail.core.jmap.CalendarEventGetResult
import dev.kosslan.mail.core.jmap.CalendarEventQueryResult
import dev.kosslan.mail.core.jmap.CalendarGetResult
import dev.kosslan.mail.core.jmap.NetworkException
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRange
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Signed-in account owning the fixtures below; qualifies every calendar key. */
internal const val TEST_LOCAL_ACCOUNT_ID: String = "local-account"

/** Fixtures shared by the calendar repository test classes. */
internal fun repository(
    storage: CalendarStorage,
    remote: CalendarRemoteDataSource,
): DefaultCalendarRepository = DefaultCalendarRepository(
    localAccountId = TEST_LOCAL_ACCOUNT_ID,
    storage = storage,
    remote = remote,
    deviceZone = ZoneId.of("America/New_York"),
    userIdentity =
        CalendarUserIdentity(
            organizerEmail = "me@example.com",
            currentUserEmails = setOf("me@example.com"),
        ),
)

internal fun julyRange(): CalendarRange = CalendarRange(
    start = LocalDateTime.parse("2026-07-01T00:00:00"),
    endExclusive = LocalDateTime.parse("2026-08-01T00:00:00"),
)

internal fun event(id: String, start: String, extra: String = ""): JsonObject = Json
    .parseToJsonElement(
        """
            {
              "id": "$id",
              "uid": "uid-$id",
              "calendarIds": {"cal-1": true},
              "title": "Event $id",
              "start": "$start"
              ${if (extra.isBlank()) "" else ",$extra"}
            }
        """.trimIndent(),
    ).jsonObject

internal fun CalendarEvent.toDraft(title: String): CalendarEventDraft = CalendarEventDraft(
    calendar = calendarKeys.single(),
    title = title,
    description = description,
    start = localStart,
    durationMinutes = 30,
    timeZone = timeZone,
    isAllDay = isAllDay,
    type = type,
)

internal class FakeCalendarStorage : CalendarStorage {
    val calendars = MutableStateFlow<List<StoredCalendar>>(emptyList())
    val events = MutableStateFlow<List<StoredCalendarEvent>>(emptyList())

    override fun observeCalendars(): Flow<List<StoredCalendar>> = calendars

    override suspend fun replaceCalendars(accountId: String, calendars: List<StoredCalendar>) {
        this.calendars.value =
            this.calendars.value.filterNot { it.accountId == accountId } + calendars
    }

    override fun observeEvents(): Flow<List<StoredCalendarEvent>> = events

    override suspend fun replaceEvents(accountId: String, events: List<StoredCalendarEvent>) {
        this.events.value =
            this.events.value.filterNot { it.accountId == accountId } + events
    }

    override suspend fun event(accountId: String, id: String): StoredCalendarEvent? =
        events.value.firstOrNull { it.accountId == accountId && it.id == id }

    override suspend fun upsertEvent(event: StoredCalendarEvent) {
        events.value =
            events.value.filterNot {
                it.accountId == event.accountId && it.id == event.id
            } + event
    }

    override suspend fun deleteEvent(accountId: String, id: String) {
        events.value =
            events.value.filterNot { it.accountId == accountId && it.id == id }
    }
}

@Suppress("TooManyFunctions") // Mirrors the full remote adapter contract.
internal class FakeCalendarRemote(
    private val accountIds: List<String> = listOf("acc-1"),
    private val calendars: Map<String, List<CalendarDto>> = emptyMap(),
    private val events: Map<String, List<JsonObject>> = emptyMap(),
    private val failureAccountIds: Set<String> = emptySet(),
) : CalendarRemoteDataSource {
    var queryReceivedDateBounds = false
    var completedRefreshPasses = 0
    var maxConcurrentRefreshPasses = 0
    private var activeRefreshPasses = 0
    var createdEvent: JsonObject? = null
    var createdSchedulingMessages: Boolean? = null
    var updatedId: String? = null
    var deletedId: String? = null
    var splitId: String? = null
    var rsvpId: String? = null
    var rsvpParticipantId: String? = null
    var rsvpReplyTo: JsonObject? = null
    var uploadedCalendar: ByteArray? = null
    var importCalendarId: String? = null
    var importedSourceIds: List<String> = emptyList()

    override val primaryAccountId: String = "acc-1"

    override fun calendarAccountIds(): List<String> = accountIds

    override suspend fun getCalendars(accountId: String): CalendarGetResult {
        if (accountId in failureAccountIds) {
            throw NetworkException("Could not refresh $accountId")
        }
        activeRefreshPasses += 1
        maxConcurrentRefreshPasses = maxOf(maxConcurrentRefreshPasses, activeRefreshPasses)
        // Give a competing refresh a chance to interleave.
        yield()
        return CalendarGetResult(calendars[accountId].orEmpty(), "calendar-$accountId")
    }

    override suspend fun queryEvents(
        calendarIds: List<String>,
        accountId: String,
    ): CalendarEventQueryResult = CalendarEventQueryResult(
        ids = events[accountId].orEmpty().map { it.getValue("id").toString().trim('"') },
        total = events[accountId].orEmpty().size,
        queryState = "query-$accountId",
    )

    override suspend fun getEvents(ids: List<String>, accountId: String): CalendarEventGetResult {
        yield()
        activeRefreshPasses -= 1
        completedRefreshPasses += 1
        return CalendarEventGetResult(
            list = events[accountId].orEmpty().filter { it["id"].toString().trim('"') in ids },
            state = "event-$accountId",
        )
    }

    override suspend fun createEvent(
        event: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ): JsonObject {
        createdEvent = event
        createdSchedulingMessages = sendSchedulingMessages
        return JsonObject(event + ("id" to Json.parseToJsonElement(""""created-1"""")))
    }

    override suspend fun updateEvent(
        id: String,
        changes: JsonObject,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ) {
        updatedId = id
    }

    override suspend fun splitRecurringEvent(
        eventId: String,
        oldSeriesChanges: JsonObject,
        futureEvent: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ): JsonObject {
        splitId = eventId
        return JsonObject(futureEvent + ("id" to Json.parseToJsonElement(""""series-2"""")))
    }

    override suspend fun deleteEvents(
        ids: List<String>,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ) {
        deletedId = ids.single()
    }

    override suspend fun rsvpEvent(
        eventId: String,
        participantId: String,
        status: CalendarParticipationStatus,
        replyTo: JsonObject?,
        accountId: String,
    ) {
        rsvpId = eventId
        rsvpParticipantId = participantId
        rsvpReplyTo = replyTo
    }

    override suspend fun uploadCalendar(bytes: ByteArray): String {
        uploadedCalendar = bytes
        return "blob-1"
    }

    override suspend fun parseCalendarBlob(blobId: String, accountId: String): List<JsonObject> =
        listOf(
            event("parsed-1", "2026-07-23T09:00:00"),
            event("parsed-2", "2026-07-24T09:00:00"),
        )

    override suspend fun createEvents(
        events: List<JsonObject>,
        calendarId: String,
        accountId: String,
    ): List<JsonObject> {
        importCalendarId = calendarId
        importedSourceIds = events.map { it.getValue("id").toString().trim('"') }
        return events.mapIndexed { index, value ->
            JsonObject(
                value +
                    ("id" to Json.parseToJsonElement(""""imported-${index + 1}"""")) +
                    (
                        "calendarIds" to
                            Json.parseToJsonElement("""{"$calendarId":true}""")
                        ),
            )
        }
    }
}
