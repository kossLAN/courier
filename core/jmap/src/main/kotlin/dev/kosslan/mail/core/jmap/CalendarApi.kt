package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.CalendarQueryAdapter
import dev.kosslan.mail.core.jmap.stalwart.JsCalendarRuleNormalizer
import java.time.ZoneId
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Calendar/get result with the state token needed by delta synchronization. */
public data class CalendarGetResult(public val list: List<CalendarDto>, public val state: String)

/** CalendarEvent/query result without server-side date filtering. */
public data class CalendarEventQueryResult(
    public val ids: List<String>,
    public val total: Int,
    public val queryState: String,
)

/** Opaque JSCalendar event bodies with their CalendarEvent/get state token. */
public data class CalendarEventGetResult(
    public val list: List<JsonObject>,
    public val state: String,
)

/** Participation states accepted by Stalwart's scheduling implementation. */
public enum class ParticipationStatus(public val wireValue: String) {
    /** Attend the event. */
    ACCEPTED("accepted"),

    /** Do not attend the event. */
    DECLINED("declined"),

    /** Tentatively attend the event. */
    TENTATIVE("tentative"),
}

/**
 * Typed JMAP Calendars operations for one connected [JmapClient].
 *
 * JSCalendar event bodies remain opaque [JsonObject] values. The injected
 * [deviceTimeZone] keeps floating-time interpretation testable and independent
 * of Android framework APIs.
 */
public class CalendarApi(
    private val client: JmapClient,
    private val deviceTimeZone: () -> String? = { ZoneId.systemDefault().id },
) {
    /** Fetches calendars from [accountId]. */
    public suspend fun getCalendars(accountId: String = client.accountId): CalendarGetResult {
        val response =
            client.request {
                call(CalendarGetMethod, CalendarGetArgs(accountId))
            }
        return CalendarGetResult(response.list, response.state)
    }

    /**
     * Queries raw event ids for [calendarIds].
     *
     * Date bounds are deliberately absent because Stalwart rejects them.
     */
    public suspend fun queryEvents(
        calendarIds: List<String>,
        accountId: String = client.accountId,
    ): CalendarEventQueryResult {
        val response =
            client.request {
                call(
                    CalendarEventQueryMethod,
                    CalendarEventQueryArgs(
                        accountId = accountId,
                        filter = CalendarQueryAdapter.filter(calendarIds),
                        timeZone = deviceTimeZone(),
                    ),
                )
            }
        return CalendarEventQueryResult(
            ids = response.ids,
            total = response.total,
            queryState = response.queryState,
        )
    }

    /** Fetches and normalizes JSCalendar bodies identified by [ids]. */
    public suspend fun getEvents(
        ids: List<String>,
        accountId: String = client.accountId,
    ): CalendarEventGetResult {
        if (ids.isEmpty()) return CalendarEventGetResult(emptyList(), "")
        val events = mutableListOf<JsonObject>()
        var state = ""
        ids.chunked(client.maxObjectsInGet()).forEach { batch ->
            val response =
                client.request {
                    call(
                        CalendarEventGetMethod,
                        CalendarEventGetArgs(
                            accountId = accountId,
                            ids = batch,
                            properties = CALENDAR_EVENT_PROPERTIES,
                            timeZone = deviceTimeZone(),
                        ),
                    )
                }
            events += response.list.map(JsCalendarRuleNormalizer::fromWire)
            state = response.state
        }
        return CalendarEventGetResult(
            list = events,
            state = state,
        )
    }

    /** Creates [event] in [calendarId] and returns the merged normalized body. */
    public suspend fun createEvent(
        event: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean? = null,
        accountId: String = client.accountId,
    ): JsonObject {
        val payload =
            JsCalendarRuleNormalizer.toWire(
                buildJsonObject {
                    event.forEach(::put)
                    put(
                        "calendarIds",
                        buildJsonObject { put(calendarId, JsonPrimitive(true)) },
                    )
                },
            )
        val response =
            client.request {
                call(
                    CalendarEventSetMethod,
                    CalendarEventSetArgs(
                        accountId = accountId,
                        create = mapOf(NEW_EVENT_CREATION_ID to payload),
                        sendSchedulingMessages = sendSchedulingMessages,
                    ),
                )
            }
        response.notCreated[NEW_EVENT_CREATION_ID]?.raiseCalendarSetError()
        val created =
            response.created[NEW_EVENT_CREATION_ID]
                ?: throw ProtocolException("CalendarEvent/set omitted the created event")
        return JsCalendarRuleNormalizer.fromWire(
            JsonObject(payload + created),
        )
    }

    /** Applies [changes] to the event identified by [id]. */
    public suspend fun updateEvent(
        id: String,
        changes: JsonObject,
        sendSchedulingMessages: Boolean? = null,
        accountId: String = client.accountId,
    ) {
        val response =
            client.request {
                call(
                    CalendarEventSetMethod,
                    CalendarEventSetArgs(
                        accountId = accountId,
                        update = mapOf(id to JsCalendarRuleNormalizer.toWire(changes)),
                        sendSchedulingMessages = sendSchedulingMessages,
                    ),
                )
            }
        response.notUpdated[id]?.raiseCalendarSetError()
    }

    /**
     * Splits a recurring event at one occurrence in a single CalendarEvent/set.
     *
     * Keeping the truncation and successor creation in one JMAP method avoids
     * exposing an accidentally duplicated or missing future series between
     * separate network requests.
     */
    public suspend fun splitRecurringEvent(
        eventId: String,
        oldSeriesChanges: JsonObject,
        futureEvent: JsonObject,
        calendarId: String,
        sendSchedulingMessages: Boolean? = null,
        accountId: String = client.accountId,
    ): JsonObject {
        val futurePayload = futureEvent.inCalendar(calendarId)
        val response =
            client.request {
                call(
                    CalendarEventSetMethod,
                    CalendarEventSetArgs(
                        accountId = accountId,
                        create = mapOf(FUTURE_EVENT_CREATION_ID to futurePayload),
                        update =
                            mapOf(
                                eventId to
                                    JsCalendarRuleNormalizer.toWire(oldSeriesChanges),
                            ),
                        sendSchedulingMessages = sendSchedulingMessages,
                    ),
                )
            }
        response.notUpdated[eventId]?.raiseCalendarSetError()
        response.notCreated[FUTURE_EVENT_CREATION_ID]?.raiseCalendarSetError()
        val created =
            response.created[FUTURE_EVENT_CREATION_ID]
                ?: throw ProtocolException("CalendarEvent/set omitted the future event")
        return JsCalendarRuleNormalizer.fromWire(JsonObject(futurePayload + created))
    }

    /** Permanently destroys [ids]. */
    public suspend fun deleteEvents(
        ids: List<String>,
        sendSchedulingMessages: Boolean? = null,
        accountId: String = client.accountId,
    ) {
        val response =
            client.request {
                call(
                    CalendarEventSetMethod,
                    CalendarEventSetArgs(
                        accountId = accountId,
                        destroy = ids,
                        sendSchedulingMessages = sendSchedulingMessages,
                    ),
                )
            }
        ids.firstNotNullOfOrNull(response.notDestroyed::get)?.raiseCalendarSetError()
    }

    /**
     * Patches one participant status and asks Stalwart to send the iTIP reply.
     *
     * [participantId] is escaped as an RFC 6901 JSON Pointer segment.
     */
    public suspend fun rsvpEvent(
        eventId: String,
        participantId: String,
        status: ParticipationStatus,
        replyTo: JsonObject? = null,
        accountId: String = client.accountId,
    ) {
        val escapedParticipantId =
            participantId
                .replace("~", "~0")
                .replace("/", "~1")
        val patch =
            buildJsonObject {
                put(
                    "participants/$escapedParticipantId/participationStatus",
                    JsonPrimitive(status.wireValue),
                )
                replyTo?.let { put("replyTo", it) }
            }
        updateEvent(
            id = eventId,
            changes = patch,
            sendSchedulingMessages = true,
            accountId = accountId,
        )
    }
}

internal fun JsonObject.inCalendar(calendarId: String): JsonObject =
    JsCalendarRuleNormalizer.toWire(
        buildJsonObject {
            this@inCalendar.forEach(::put)
            put(
                "calendarIds",
                buildJsonObject { put(calendarId, JsonPrimitive(true)) },
            )
        },
    )

internal fun JsonObject.raiseCalendarSetError(): Nothing {
    val type = this["type"]?.jsonPrimitive?.content ?: "serverFail"
    val description = this["description"]?.jsonPrimitive?.content
    throw MethodErrorException(type, description, this)
}

private const val NEW_EVENT_CREATION_ID = "new-event"
private const val FUTURE_EVENT_CREATION_ID = "future"
