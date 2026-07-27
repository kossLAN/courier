package dev.kosslan.mail.core.jmap.stalwart

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Builds Stalwart-compatible CalendarEvent/query filters.
 *
 * Stalwart rejects the draft `inCalendars` array and `after`/`before`
 * conditions with `unsupportedFilter`. Since the RN implementation observed
 * this behavior, each calendar is sent as a singular `inCalendar` condition
 * and date filtering remains client-side.
 */
public object CalendarQueryAdapter {
    /** Returns a calendar-membership filter, or `null` to query every calendar. */
    public fun filter(calendarIds: List<String>): JsonObject? = when (calendarIds.size) {
        0 -> null

        1 -> inCalendar(calendarIds.single())

        else ->
            JsonObject(
                mapOf(
                    "operator" to JsonPrimitive("OR"),
                    "conditions" to JsonArray(calendarIds.map(::inCalendar)),
                ),
            )
    }

    private fun inCalendar(id: String): JsonObject =
        JsonObject(mapOf("inCalendar" to JsonPrimitive(id)))
}
