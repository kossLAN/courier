package dev.kosslan.mail.core.jmap

import dev.kosslan.mail.core.jmap.stalwart.JsCalendarRuleNormalizer
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** CalendarEvent import operations for one connected [JmapClient]. */
public class CalendarImportApi(private val client: JmapClient) {
    /** Creates [events] in one CalendarEvent/set for efficient iCalendar import. */
    public suspend fun createEvents(
        events: List<JsonObject>,
        calendarId: String,
        accountId: String = client.accountId,
    ): List<JsonObject> {
        if (events.isEmpty()) return emptyList()
        val payloads =
            events.mapIndexed { index, event ->
                "$EVENT_CREATION_ID_PREFIX$index" to event.inCalendar(calendarId)
            }.toMap()
        val response =
            client.request {
                call(
                    CalendarEventSetMethod,
                    CalendarEventSetArgs(accountId = accountId, create = payloads),
                )
            }
        payloads.keys.firstNotNullOfOrNull(response.notCreated::get)?.raiseCalendarSetError()
        return payloads.mapNotNull { (creationId, payload) ->
            response.created[creationId]?.let { created ->
                JsCalendarRuleNormalizer.fromWire(JsonObject(payload + created))
            }
        }
    }

    /** Parses an uploaded iCalendar blob through Stalwart's CalendarEvent/parse. */
    public suspend fun parseCalendarBlob(
        blobId: String,
        accountId: String = client.accountId,
    ): List<JsonObject> {
        val response =
            client.request {
                call(
                    CalendarEventParseMethod,
                    CalendarEventParseArgs(accountId, listOf(blobId)),
                )
            }
        response.requireParsed(blobId)
        return response.parsed[blobId]
            ?.toCalendarEvents()
            .orEmpty()
            .map(JsCalendarRuleNormalizer::fromWire)
    }
}

private fun CalendarEventParseResponse.requireParsed(blobId: String) {
    when {
        blobId in notParsable -> throw ProtocolException("Invalid calendar file format")
        blobId in notFound -> throw ProtocolException("Uploaded calendar file was not found")
    }
}

private fun JsonElement.toCalendarEvents(): List<JsonObject> = when (this) {
    is JsonObject -> listOf(this)
    is JsonArray -> mapNotNull { it as? JsonObject }
    else -> throw ProtocolException("CalendarEvent/parse returned invalid data")
}

private const val EVENT_CREATION_ID_PREFIX = "event-"
