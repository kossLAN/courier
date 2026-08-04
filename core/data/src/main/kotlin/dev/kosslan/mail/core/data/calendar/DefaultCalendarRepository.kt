package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.common.AppError
import dev.kosslan.mail.core.common.AppResult
import dev.kosslan.mail.core.jmap.AuthenticationException
import dev.kosslan.mail.core.jmap.JmapException
import dev.kosslan.mail.core.jmap.MethodErrorException
import dev.kosslan.mail.core.jmap.NetworkException
import dev.kosslan.mail.core.jmap.ProtocolException
import dev.kosslan.mail.core.jmap.RateLimitException
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRange
import dev.kosslan.mail.core.model.RecurrenceEditScope
import java.time.DateTimeException
import java.time.ZoneId
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Suppress("TooManyFunctions") // Coordinates one cache and its mutation planner.
internal class DefaultCalendarRepository(
    private val localAccountId: String,
    private val storage: CalendarStorage,
    private val remote: CalendarRemoteDataSource,
    private val deviceZone: ZoneId = ZoneId.systemDefault(),
    private val userIdentity: CalendarUserIdentity = CalendarUserIdentity(),
    private val newUid: () -> String = { UUID.randomUUID().toString() },
    private val mutationPlanner: RecurrenceMutationPlanner = RecurrenceMutationPlanner(),
) : CalendarRepository {
    override fun observeCalendars(): Flow<List<Calendar>> =
        storage.observeDomainCalendars(localAccountId, remote.primaryAccountId)

    override fun observeEvents(
        range: CalendarRange,
        visibleCalendars: Set<CalendarKey>,
    ): Flow<List<CalendarEvent>> = storage.observeDomainEvents(
        range = range,
        visibleCalendars = visibleCalendars,
        localAccountId = localAccountId,
        deviceZone = deviceZone,
        currentUserEmails = userIdentity.currentUserEmails,
    )

    // Screen entry, pull-to-refresh, and the session-wide sync pass can all
    // trigger a refresh at once; each pass is read-then-replace, so without
    // single-flighting an older snapshot could overwrite a newer one or wipe
    // an optimistic upsert from a concurrent mutation.
    private val refreshMutex = Mutex()

    override suspend fun refresh(): AppResult<Unit> = refreshMutex.withLock {
        calendarResult {
            refreshAccount(remote.primaryAccountId)
            remote
                .calendarAccountIds()
                .asSequence()
                .filterNot { it == remote.primaryAccountId }
                .distinct()
                .forEach { accountId -> refreshSharedAccount(accountId) }
        }
    }

    override suspend fun createEvent(draft: CalendarEventDraft): AppResult<CalendarEvent> =
        calendarResult {
            val payload = draft.toJson(uid = newUid(), organizerEmail = userIdentity.organizerEmail)
            val created =
                remote.createEvent(
                    event = payload,
                    calendarId = draft.calendar.id,
                    sendSchedulingMessages = payload.hasParticipants(),
                    accountId = draft.calendar.accountId,
                )
            val stored = created.toStoredEvent(draft.calendar.accountId)
            storage.upsertEvent(stored)
            stored
                .toLibEvent()
                .toDomain(stored, localAccountId, deviceZone, userIdentity.currentUserEmails)
        }

    override suspend fun updateEvent(
        event: CalendarEvent,
        draft: CalendarEventDraft,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> = calendarResult {
        val master = requireMaster(event)
        val changes =
            draft.toJson(
                organizerEmail = userIdentity.organizerEmail,
                includeCalendar = scope != RecurrenceEditScope.THIS,
                includeRecurrence = scope != RecurrenceEditScope.THIS,
            )
        val plan =
            mutationPlanner.planEdit(
                master = master,
                occurrenceStart = event.localStart,
                changes = changes,
                scope = scope,
                successorUid = newUid(),
            )
        execute(plan, master, master.hasParticipants() || changes.hasParticipants())
    }

    override suspend fun deleteEvent(
        event: CalendarEvent,
        scope: RecurrenceEditScope,
    ): AppResult<Unit> = calendarResult {
        val master = requireMaster(event)
        val plan = mutationPlanner.planDelete(master, event.localStart, scope)
        execute(plan, master, master.hasParticipants())
    }

    override suspend fun rsvp(
        event: CalendarEvent,
        participantId: String,
        status: CalendarParticipationStatus,
    ): AppResult<Unit> = calendarResult {
        val master = requireMaster(event)
        remote.rsvpEvent(
            eventId = master.id,
            participantId = participantId,
            status = status,
            replyTo = master.rsvpReplyTo(),
            accountId = master.accountId,
        )
        storage.upsertEvent(master.withParticipantStatus(participantId, status.wireValue))
    }

    override suspend fun importIcs(bytes: ByteArray, calendar: CalendarKey): AppResult<Int> =
        calendarResult {
            require(bytes.isNotEmpty()) { "Calendar file is empty" }
            val blobId = remote.uploadCalendar(bytes)
            val parsed =
                remote
                    .parseCalendarBlob(blobId, calendar.accountId)
                    .filter { it["start"] != null }
            val existingUids = existingEventUids(calendar.accountId)
            val importable =
                parsed.filter { event ->
                    event["uid"]?.jsonPrimitive?.contentOrNull !in existingUids
                }
            if (importable.isEmpty()) return@calendarResult 0
            val created =
                remote.createEvents(
                    events = importable,
                    calendarId = calendar.id,
                    accountId = calendar.accountId,
                )
            created.forEach { event ->
                storage.upsertEvent(event.toStoredEvent(calendar.accountId))
            }
            created.size
        }

    private suspend fun refreshAccount(accountId: String) {
        val calendars = remote.getCalendars(accountId)
        val storedCalendars = calendars.list.map { it.toStored(accountId) }
        val query = remote.queryEvents(storedCalendars.map { it.id }, accountId)
        val events = remote.getEvents(query.ids, accountId)
        storage.replaceCalendars(accountId, storedCalendars)
        storage.replaceEvents(accountId, events.list.map { it.toStoredEvent(accountId) })
    }

    private suspend fun refreshSharedAccount(accountId: String) {
        try {
            refreshAccount(accountId)
        } catch (error: JmapException) {
            CALENDAR_LOGGER.log(
                Level.WARNING,
                "Could not refresh shared calendar account $accountId",
                error,
            )
        }
    }

    private suspend fun existingEventUids(accountId: String): Set<String> = try {
        val ids = remote.queryEvents(emptyList(), accountId).ids
        remote
            .getEvents(ids, accountId)
            .list
            .mapNotNullTo(mutableSetOf()) { event ->
                event["uid"]?.jsonPrimitive?.contentOrNull
            }
    } catch (error: JmapException) {
        CALENDAR_LOGGER.log(
            Level.WARNING,
            "Could not enumerate calendar event UIDs before import",
            error,
        )
        emptySet()
    }

    private suspend fun requireMaster(event: CalendarEvent) =
        requireNotNull(storage.event(event.key.accountId, event.serverId)) {
            "Calendar event ${event.serverId} is not cached"
        }

    private suspend fun execute(
        plan: CalendarMutationPlan,
        master: dev.kosslan.mail.core.database.StoredCalendarEvent,
        sendSchedulingMessages: Boolean,
    ) {
        when (plan) {
            is CalendarMutationPlan.Update -> {
                remote.updateEvent(
                    id = plan.eventId,
                    changes = plan.changes,
                    sendSchedulingMessages = sendSchedulingMessages,
                    accountId = master.accountId,
                )
                storage.upsertEvent(master.merge(plan.changes))
            }

            is CalendarMutationPlan.Split -> {
                val created =
                    remote.splitRecurringEvent(
                        eventId = plan.eventId,
                        oldSeriesChanges = plan.oldSeriesChanges,
                        futureEvent = plan.futureEvent,
                        calendarId = plan.calendarId,
                        sendSchedulingMessages = sendSchedulingMessages,
                        accountId = master.accountId,
                    )
                storage.upsertEvent(master.merge(plan.oldSeriesChanges))
                storage.upsertEvent(created.toStoredEvent(master.accountId))
            }

            is CalendarMutationPlan.Destroy -> {
                remote.deleteEvents(
                    ids = listOf(plan.eventId),
                    sendSchedulingMessages = sendSchedulingMessages,
                    accountId = master.accountId,
                )
                storage.deleteEvent(master.accountId, master.id)
            }
        }
    }
}

private fun dev.kosslan.mail.core.database.StoredCalendarEvent.merge(
    changes: JsonObject,
): dev.kosslan.mail.core.database.StoredCalendarEvent {
    val payload = Json.parseToJsonElement(payloadJson).jsonObject
    // A null change clears the property; drop the key so the cached master
    // matches what the server stores instead of keeping a literal null.
    return JsonObject((payload + changes).filterValues { it !is JsonNull })
        .toStoredEvent(accountId)
}

private fun dev.kosslan.mail.core.database.StoredCalendarEvent.hasParticipants(): Boolean = Json
    .parseToJsonElement(payloadJson)
    .jsonObject
    .hasParticipants()

private fun JsonObject.hasParticipants(): Boolean =
    (this["participants"] as? JsonObject)?.isNotEmpty() == true

private fun dev.kosslan.mail.core.database.StoredCalendarEvent.withParticipantStatus(
    participantId: String,
    status: String,
): dev.kosslan.mail.core.database.StoredCalendarEvent {
    val payload = Json.parseToJsonElement(payloadJson).jsonObject
    val participants = (payload["participants"] as? JsonObject).orEmpty()
    val participant =
        requireNotNull(participants[participantId] as? JsonObject) {
            "Calendar participant $participantId is not cached"
        }
    val updatedParticipants =
        JsonObject(
            participants +
                (
                    participantId to
                        JsonObject(
                            participant +
                                ("participationStatus" to JsonPrimitive(status)),
                        )
                    ),
        )
    return JsonObject(payload + ("participants" to updatedParticipants)).toStoredEvent(accountId)
}

private fun dev.kosslan.mail.core.database.StoredCalendarEvent.rsvpReplyTo(): JsonObject? {
    val payload = Json.parseToJsonElement(payloadJson).jsonObject
    val explicitReplyTo = payload["replyTo"] as? JsonObject
    if (explicitReplyTo != null) return explicitReplyTo
    return payload["organizerCalendarAddress"]
        ?.jsonPrimitive
        ?.contentOrNull
        ?.let { organizer ->
            val address =
                if (organizer.startsWith("mailto:", ignoreCase = true)) {
                    organizer
                } else {
                    "mailto:$organizer"
                }
            JsonObject(mapOf("imip" to JsonPrimitive(address)))
        }
}

internal suspend fun <Value> calendarResult(block: suspend () -> Value): AppResult<Value> = try {
    AppResult.Success(block())
} catch (error: JmapException) {
    logCalendarFailure(error)
    AppResult.Failure(error.toCalendarAppError())
} catch (error: DateTimeException) {
    logCalendarFailure(error)
    AppResult.Failure(AppError.Protocol(error.message))
} catch (error: SerializationException) {
    logCalendarFailure(error)
    AppResult.Failure(AppError.Protocol(error.message))
} catch (error: IllegalArgumentException) {
    logCalendarFailure(error)
    AppResult.Failure(AppError.Protocol(error.message))
}

/** Log-and-map: keeps a rejected write diagnosable from a device log. */
private fun logCalendarFailure(error: Exception) {
    CALENDAR_LOGGER.log(Level.WARNING, "Calendar operation failed", error)
}

private fun JmapException.toCalendarAppError(): AppError = when (this) {
    is AuthenticationException -> AppError.Authentication(message)
    is NetworkException -> AppError.Network(message)
    is RateLimitException -> AppError.RateLimited(retryAfterMillis)
    is MethodErrorException -> AppError.Method(type, description)
    is ProtocolException -> AppError.Protocol(message)
}

private val CALENDAR_LOGGER: Logger =
    Logger.getLogger(DefaultCalendarRepository::class.java.name)

internal data class CalendarUserIdentity(
    val organizerEmail: String? = null,
    val currentUserEmails: Set<String> = setOfNotNull(organizerEmail),
)
