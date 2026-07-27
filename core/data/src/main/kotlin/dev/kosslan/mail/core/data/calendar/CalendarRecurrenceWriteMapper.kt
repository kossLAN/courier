package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.model.CalendarRecurrenceDay
import dev.kosslan.mail.core.model.CalendarRecurrenceRule
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun CalendarRecurrenceRule.toJson(): JsonObject = buildJsonObject {
    put("@type", "RecurrenceRule")
    put("frequency", frequency.wireValue)
    put("interval", interval.coerceAtLeast(1))
    count?.let { put("count", it.coerceAtLeast(1)) }
    until?.let { put("until", it.format(WIRE_RECURRENCE_DATE_TIME)) }
    val selectors =
        daySelectors.ifEmpty {
            weekDays.map(::CalendarRecurrenceDay)
        }
    if (selectors.isNotEmpty()) {
        put(
            "byDay",
            JsonArray(
                selectors.sortedBy { WEEKDAY_ORDER.indexOf(it.day) }.map { selector ->
                    buildJsonObject {
                        put("day", selector.day)
                        selector.nthOfPeriod?.let { put("nthOfPeriod", it) }
                    }
                },
            ),
        )
    }
    putStringSelectors("byMonth", months)
    putIntSelectors("byMonthDay", monthDays)
    putIntSelectors("byYearDay", yearDays)
    putIntSelectors("byWeekNo", weekNumbers)
    putIntSelectors("byHour", hours)
    putIntSelectors("byMinute", minutes)
    putIntSelectors("bySecond", seconds)
    putIntSelectors("bySetPosition", setPositions)
    put("rscale", "gregorian")
    put("skip", "omit")
    put("firstDayOfWeek", "mo")
}

private fun kotlinx.serialization.json.JsonObjectBuilder.putStringSelectors(
    name: String,
    values: Set<String>,
) {
    if (values.isNotEmpty()) {
        put(name, JsonArray(values.sorted().map(::JsonPrimitive)))
    }
}

private fun kotlinx.serialization.json.JsonObjectBuilder.putIntSelectors(
    name: String,
    values: Set<Int>,
) {
    if (values.isNotEmpty()) {
        put(name, JsonArray(values.sorted().map(::JsonPrimitive)))
    }
}

private val WIRE_RECURRENCE_DATE_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
private val WEEKDAY_ORDER: List<String> =
    listOf("mo", "tu", "we", "th", "fr", "sa", "su")
