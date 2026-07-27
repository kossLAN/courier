package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.jmap.BlobClient
import dev.kosslan.mail.core.jmap.CalendarApi
import dev.kosslan.mail.core.jmap.CalendarEventGetResult
import dev.kosslan.mail.core.jmap.CalendarEventQueryResult
import dev.kosslan.mail.core.jmap.CalendarGetResult
import dev.kosslan.mail.core.jmap.CalendarImportApi
import dev.kosslan.mail.core.jmap.JmapCapabilities
import dev.kosslan.mail.core.jmap.JmapClient
import dev.kosslan.mail.core.jmap.ParticipationStatus
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import kotlinx.serialization.json.JsonObject

@Suppress("TooManyFunctions") // Full internal calendar adapter contract.
internal interface CalendarRemoteDataSource {
    val primaryAccountId: String

    fun calendarAccountIds(): List<String>

    suspend fun getCalendars(accountId: String): CalendarGetResult

    suspend fun queryEvents(calendarIds: List<String>, accountId: String): CalendarEventQueryResult

    suspend fun getEvents(ids: List<String>, accountId: String): CalendarEventGetResult

    suspend fun createEvent(
        event: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ): JsonObject

    suspend fun updateEvent(
        id: String,
        changes: JsonObject,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    )

    suspend fun splitRecurringEvent(
        eventId: String,
        oldSeriesChanges: JsonObject,
        futureEvent: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ): JsonObject

    suspend fun deleteEvents(
        ids: List<String>,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    )

    suspend fun rsvpEvent(
        eventId: String,
        participantId: String,
        status: CalendarParticipationStatus,
        replyTo: JsonObject?,
        accountId: String,
    )

    suspend fun uploadCalendar(bytes: ByteArray): String

    suspend fun parseCalendarBlob(blobId: String, accountId: String): List<JsonObject>

    suspend fun createEvents(
        events: List<JsonObject>,
        calendarId: String,
        accountId: String,
    ): List<JsonObject>
}

@Suppress("TooManyFunctions") // Thin delegation from the data boundary to focused JMAP clients.
internal class JmapCalendarRemoteDataSource(
    private val client: JmapClient,
    private val api: CalendarApi,
    private val importApi: CalendarImportApi,
    private val blobClient: BlobClient,
) : CalendarRemoteDataSource {
    override val primaryAccountId: String
        get() = client.accountId

    override fun calendarAccountIds(): List<String> {
        val session = client.currentSession ?: return emptyList()
        val primary = primaryAccountId
        val shared =
            session.accounts
                .filter { (id, account) ->
                    id != primary &&
                        JmapCapabilities.CALENDARS in account.accountCapabilities
                }.keys
        return listOf(primary) + shared
    }

    override suspend fun getCalendars(accountId: String): CalendarGetResult =
        api.getCalendars(accountId)

    override suspend fun queryEvents(
        calendarIds: List<String>,
        accountId: String,
    ): CalendarEventQueryResult = api.queryEvents(calendarIds, accountId)

    override suspend fun getEvents(ids: List<String>, accountId: String): CalendarEventGetResult =
        api.getEvents(ids, accountId)

    override suspend fun createEvent(
        event: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ): JsonObject = api.createEvent(event, calendarId, sendSchedulingMessages, accountId)

    override suspend fun updateEvent(
        id: String,
        changes: JsonObject,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ) {
        api.updateEvent(id, changes, sendSchedulingMessages, accountId)
    }

    override suspend fun splitRecurringEvent(
        eventId: String,
        oldSeriesChanges: JsonObject,
        futureEvent: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ): JsonObject = api.splitRecurringEvent(
        eventId,
        oldSeriesChanges,
        futureEvent,
        calendarId,
        sendSchedulingMessages,
        accountId,
    )

    override suspend fun deleteEvents(
        ids: List<String>,
        sendSchedulingMessages: Boolean?,
        accountId: String,
    ) {
        api.deleteEvents(ids, sendSchedulingMessages, accountId)
    }

    override suspend fun rsvpEvent(
        eventId: String,
        participantId: String,
        status: CalendarParticipationStatus,
        replyTo: JsonObject?,
        accountId: String,
    ) {
        api.rsvpEvent(
            eventId = eventId,
            participantId = participantId,
            status = ParticipationStatus.valueOf(status.name),
            replyTo = replyTo,
            accountId = accountId,
        )
    }

    override suspend fun uploadCalendar(bytes: ByteArray): String =
        blobClient.upload(bytes, CALENDAR_MEDIA_TYPE).blobId

    override suspend fun parseCalendarBlob(blobId: String, accountId: String): List<JsonObject> =
        importApi.parseCalendarBlob(blobId, accountId)

    override suspend fun createEvents(
        events: List<JsonObject>,
        calendarId: String,
        accountId: String,
    ): List<JsonObject> = importApi.createEvents(events, calendarId, accountId)
}

private const val CALENDAR_MEDIA_TYPE = "text/calendar"
