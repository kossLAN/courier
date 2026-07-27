package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.model.RecurrenceEditScope
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

internal sealed interface CalendarMutationPlan {
    data class Update(val eventId: String, val changes: JsonObject) : CalendarMutationPlan

    data class Split(
        val eventId: String,
        val oldSeriesChanges: JsonObject,
        val futureEvent: JsonObject,
        val calendarId: String,
    ) : CalendarMutationPlan

    data class Destroy(val eventId: String) : CalendarMutationPlan
}

internal class RecurrenceMutationPlanner {
    fun planEdit(
        master: StoredCalendarEvent,
        occurrenceStart: LocalDateTime,
        changes: JsonObject,
        scope: RecurrenceEditScope,
        successorUid: String,
    ): CalendarMutationPlan {
        val payload = master.payload()
        return when (scope) {
            RecurrenceEditScope.THIS ->
                CalendarMutationPlan.Update(
                    eventId = master.id,
                    changes = overrideChanges(payload, occurrenceStart, changes),
                )

            RecurrenceEditScope.THIS_AND_FUTURE ->
                split(master, payload, occurrenceStart, changes, successorUid)

            RecurrenceEditScope.ALL ->
                CalendarMutationPlan.Update(
                    eventId = master.id,
                    changes = payload.allOccurrenceChanges(occurrenceStart, changes),
                )
        }
    }

    fun planDelete(
        master: StoredCalendarEvent,
        occurrenceStart: LocalDateTime,
        scope: RecurrenceEditScope,
    ): CalendarMutationPlan {
        val payload = master.payload()
        return when (scope) {
            RecurrenceEditScope.THIS ->
                CalendarMutationPlan.Update(
                    eventId = master.id,
                    changes =
                        overrideChanges(
                            payload = payload,
                            occurrenceStart = occurrenceStart,
                            changes = JsonNull,
                        ),
                )

            RecurrenceEditScope.THIS_AND_FUTURE ->
                CalendarMutationPlan.Update(
                    eventId = master.id,
                    changes = truncateChanges(payload, occurrenceStart),
                )

            RecurrenceEditScope.ALL -> CalendarMutationPlan.Destroy(master.id)
        }
    }

    private fun split(
        master: StoredCalendarEvent,
        payload: JsonObject,
        occurrenceStart: LocalDateTime,
        changes: JsonObject,
        successorUid: String,
    ): CalendarMutationPlan.Split {
        require(payload.rules().isNotEmpty()) { "Cannot split a non-recurring event" }
        val futureStart = changes.localDateTime("start") ?: occurrenceStart
        val shift = Duration.between(occurrenceStart, futureStart)
        val oldChanges = truncateChanges(payload, occurrenceStart)
        val futureOverrides = payload.futureOverrides(occurrenceStart, shift)
        val selectedOverride = payload.overrideAt(occurrenceStart)
        val futureRules = payload.futureRules(master, occurrenceStart)
        val futurePayload =
            JsonObject(
                buildMap {
                    payload
                        .filterKeys { it !in SERVER_MANAGED_PROPERTIES }
                        .forEach(::put)
                    // Patch semantics onto a create payload: a null value
                    // clears the property, so remove the key instead of
                    // sending a literal null in CalendarEvent/set create.
                    selectedOverride?.forEach { (key, value) ->
                        if (value is JsonNull) remove(key) else put(key, value)
                    }
                    changes.forEach { (key, value) ->
                        if (value is JsonNull) remove(key) else put(key, value)
                    }
                    put("uid", JsonPrimitive(successorUid))
                    put("start", JsonPrimitive(futureStart.format(WIRE_DATE_TIME)))
                    put("recurrenceRules", futureRules)
                    if (futureOverrides.isEmpty()) {
                        remove("recurrenceOverrides")
                    } else {
                        put("recurrenceOverrides", JsonObject(futureOverrides))
                    }
                },
            )
        return CalendarMutationPlan.Split(
            eventId = master.id,
            oldSeriesChanges = oldChanges,
            futureEvent = futurePayload,
            calendarId =
                master.calendarIds.singleOrNull()
                    ?: requireNotNull(master.calendarIds.firstOrNull()) {
                        "Recurring event has no calendar"
                    },
        )
    }
}

private fun truncateChanges(payload: JsonObject, occurrenceStart: LocalDateTime): JsonObject {
    val until = occurrenceStart.minusSeconds(1).format(WIRE_DATE_TIME)
    val rules =
        JsonArray(
            payload.rules().map { rule ->
                JsonObject(rule + ("until" to JsonPrimitive(until)))
            },
        )
    val earlierOverrides =
        payload.rawOverrides().filterKeys { key ->
            key.toLocalDateTimeOrNull()?.let { it < occurrenceStart } ?: true
        }
    return JsonObject(
        buildMap {
            put("recurrenceRules", rules)
            put("recurrenceOverrides", JsonObject(earlierOverrides))
        },
    )
}

private fun overrideChanges(
    payload: JsonObject,
    occurrenceStart: LocalDateTime,
    changes: JsonElement,
): JsonObject {
    val key = occurrenceStart.format(WIRE_DATE_TIME)
    val overrides = payload.rawOverrides().toMutableMap()
    overrides[key] =
        if (changes is JsonObject) {
            JsonObject(
                (overrides[key] as? JsonObject).orEmpty() +
                    changes.filterKeys { it !in OVERRIDE_FORBIDDEN_PROPERTIES },
            )
        } else {
            changes
        }
    return JsonObject(mapOf("recurrenceOverrides" to JsonObject(overrides)))
}

private fun JsonObject.futureRules(
    master: StoredCalendarEvent,
    occurrenceStart: LocalDateTime,
): JsonArray {
    val beforeCount = master.occurrencesBefore(occurrenceStart)
    return JsonArray(
        rules().map { rule ->
            val count = rule["count"]?.jsonPrimitive?.intOrNull
            if (count == null) {
                rule
            } else {
                JsonObject(
                    rule
                        .filterKeys { it != "until" } +
                        ("count" to JsonPrimitive((count - beforeCount).coerceAtLeast(1))),
                )
            }
        },
    )
}

private fun JsonObject.futureOverrides(
    occurrenceStart: LocalDateTime,
    shift: Duration,
): Map<String, JsonElement> = rawOverrides()
    .mapNotNull { (key, value) ->
        val date = key.toLocalDateTimeOrNull() ?: return@mapNotNull key to value
        if (date <= occurrenceStart) {
            null
        } else {
            date.plus(shift).format(WIRE_DATE_TIME) to value
        }
    }.toMap()

private fun JsonObject.overrideAt(occurrenceStart: LocalDateTime): JsonObject? =
    rawOverrides()[occurrenceStart.format(WIRE_DATE_TIME)] as? JsonObject

private fun JsonObject.rules(): List<JsonObject> = (this["recurrenceRules"] as? JsonArray)
    ?.mapNotNull { it as? JsonObject }
    .orEmpty()

internal fun JsonObject.rawOverrides(): Map<String, JsonElement> =
    (this["recurrenceOverrides"] as? JsonObject).orEmpty()

internal fun JsonObject.localDateTime(name: String): LocalDateTime? = this[name]
    ?.jsonPrimitive
    ?.contentOrNull
    ?.toLocalDateTimeOrNull()

private fun StoredCalendarEvent.payload(): JsonObject =
    Json.parseToJsonElement(payloadJson) as JsonObject

internal val WIRE_DATE_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

private val SERVER_MANAGED_PROPERTIES: Set<String> =
    setOf("id", "recurrenceId", "utcStart", "utcEnd", "created", "updated")

/**
 * RFC 8984 §4.7.2 forbids these properties inside a recurrence override
 * patch; the draft-built changes object always carries `@type` (and
 * `replyTo` for meetings), so they must be stripped before patching.
 */
private val OVERRIDE_FORBIDDEN_PROPERTIES: Set<String> =
    setOf(
        "@type",
        "excludedRecurrenceRules",
        "method",
        "privacy",
        "prodId",
        "recurrenceId",
        "recurrenceOverrides",
        "recurrenceRules",
        "relatedTo",
        "replyTo",
        "sentBy",
        "timeZones",
        "uid",
    )
