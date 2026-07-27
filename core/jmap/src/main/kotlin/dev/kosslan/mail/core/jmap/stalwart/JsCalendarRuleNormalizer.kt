package dev.kosslan.mail.core.jmap.stalwart

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject

/**
 * Translates recurrence properties between Stalwart and the client model.
 *
 * Stalwart's JSCalendar 2.0 implementation uses singular `recurrenceRule` and
 * `excludedRecurrenceRule` properties. Requesting RFC 8984's plural properties
 * returns no recurrence data. The RN implementation also observed arrays from
 * events created over JMAP, so reads deliberately accept both wire shapes.
 */
public object JsCalendarRuleNormalizer {
    /** Converts singular wire recurrence properties into internal plural arrays. */
    public fun fromWire(event: JsonObject): JsonObject {
        val normalized = event.toMutableMap()
        var changed = false
        RECURRENCE_KEYS.forEach { (plural, singular) ->
            if (singular in event && plural !in event) {
                normalized[plural] = pluralize(event.getValue(singular))
                normalized.remove(singular)
                changed = true
            }
        }
        return if (changed) JsonObject(normalized) else event
    }

    /**
     * Converts internal recurrence arrays to Stalwart's singular properties.
     *
     * Empty arrays become explicit JSON null so removing recurrence
     * round-trips. Null-valued fields inside the selected rule are omitted.
     */
    public fun toWire(event: JsonObject): JsonObject {
        val wire = event.toMutableMap()
        var changed = false
        RECURRENCE_KEYS.forEach { (plural, singular) ->
            val rules = event[plural] ?: return@forEach
            wire.remove(plural)
            wire[singular] = singularize(rules)
            changed = true
        }
        return if (changed) JsonObject(wire) else event
    }

    private fun pluralize(value: JsonElement): JsonElement =
        if (value is JsonObject) JsonArray(listOf(value)) else value

    private fun singularize(value: JsonElement): JsonElement = when (value) {
        !is JsonArray -> value

        else ->
            when (val first = value.firstOrNull()) {
                null -> JsonNull
                !is JsonObject -> first
                else -> JsonObject(first.filterValues { it !== JsonNull })
            }
    }

    private val RECURRENCE_KEYS =
        mapOf(
            "recurrenceRules" to "recurrenceRule",
            "excludedRecurrenceRules" to "excludedRecurrenceRule",
        )
}
