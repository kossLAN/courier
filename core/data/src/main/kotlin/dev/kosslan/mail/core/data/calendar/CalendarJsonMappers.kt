package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.lib.jscalendar.CalendarAlert
import dev.kosslan.mail.lib.jscalendar.CalendarTrigger
import dev.kosslan.mail.lib.jscalendar.RecurrenceDay
import dev.kosslan.mail.lib.jscalendar.RecurrenceOverride
import dev.kosslan.mail.lib.jscalendar.RecurrenceRule
import dev.kosslan.mail.lib.jscalendar.alertsToReminders
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

internal fun JsonObject.rules(name: String): List<RecurrenceRule> = (this[name] as? JsonArray)
    ?.mapNotNull { it as? JsonObject }
    ?.mapNotNull(JsonObject::toRule)
    .orEmpty()

private fun JsonObject.toRule(): RecurrenceRule? {
    val frequency = string("frequency") ?: return null
    return RecurrenceRule(
        frequency = frequency,
        interval = int("interval") ?: 1,
        count = int("count"),
        until = string("until"),
        byDay =
            (this["byDay"] as? JsonArray)
                ?.mapNotNull { value -> (value as? JsonObject)?.toRecurrenceDay() }
                .orEmpty(),
        byMonth = stringArray("byMonth"),
        byMonthDay = intArray("byMonthDay"),
        byYearDay = intArray("byYearDay"),
        byWeekNo = intArray("byWeekNo"),
        byHour = intArray("byHour"),
        byMinute = intArray("byMinute"),
        bySecond = intArray("bySecond"),
        bySetPosition = intArray("bySetPosition"),
    )
}

private fun JsonObject.toRecurrenceDay(): RecurrenceDay? =
    string("day")?.let { day -> RecurrenceDay(day, int("nthOfPeriod")) }

private fun JsonObject.stringArray(name: String): List<String> = (this[name] as? JsonArray)
    ?.mapNotNull { it.jsonPrimitive.contentOrNull }
    .orEmpty()

private fun JsonObject.intArray(name: String): List<Int> = (this[name] as? JsonArray)
    ?.mapNotNull { it.jsonPrimitive.intOrNull }
    .orEmpty()

internal fun JsonObject.overrides(): Map<String, RecurrenceOverride> =
    (this["recurrenceOverrides"] as? JsonObject)
        ?.mapValues { (_, value) ->
            when (value) {
                JsonNull -> RecurrenceOverride(excluded = true)

                is JsonObject ->
                    RecurrenceOverride(
                        excluded = value.boolean("excluded"),
                        title = value.string("title"),
                        start = value.string("start"),
                        duration = value.string("duration"),
                        utcStart = value.string("utcStart"),
                        utcEnd = value.string("utcEnd"),
                        timeZone = value.string("timeZone"),
                        showWithoutTime =
                            value["showWithoutTime"]?.jsonPrimitive?.booleanOrNull,
                    )

                else -> RecurrenceOverride()
            }
        }.orEmpty()

internal fun JsonObject.reminders(): List<Int> {
    val alerts =
        (this["alerts"] as? JsonObject)
            ?.mapNotNull { (id, value) ->
                val alert = value as? JsonObject ?: return@mapNotNull null
                val trigger = alert["trigger"] as? JsonObject
                id to
                    CalendarAlert(
                        trigger = CalendarTrigger(trigger?.string("offset")),
                        action = alert.string("action") ?: "display",
                    )
            }?.toMap()
    return alertsToReminders(alerts).map { it.minutesBefore }
}
