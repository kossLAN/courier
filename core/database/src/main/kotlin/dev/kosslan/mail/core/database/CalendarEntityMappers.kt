package dev.kosslan.mail.core.database

import org.json.JSONArray

internal fun CalendarEntity.toStored(): StoredCalendar = StoredCalendar(
    accountId = accountId,
    id = id,
    name = name,
    description = description,
    color = color,
    isVisible = isVisible,
    isSubscribed = isSubscribed,
    isDefault = isDefault,
    sortOrder = sortOrder,
    myRightsJson = myRightsJson,
)

internal fun StoredCalendar.toEntity(): CalendarEntity = CalendarEntity(
    accountId = accountId,
    id = id,
    name = name,
    description = description,
    color = color,
    isVisible = isVisible,
    isSubscribed = isSubscribed,
    isDefault = isDefault,
    sortOrder = sortOrder,
    myRightsJson = myRightsJson,
)

internal fun CalendarEventEntity.toStored(): StoredCalendarEvent = StoredCalendarEvent(
    accountId = accountId,
    id = id,
    calendarIds = calendarIdsJson.toStringSet(),
    title = title,
    start = start,
    payloadJson = payloadJson,
)

internal fun StoredCalendarEvent.toEntity(): CalendarEventEntity = CalendarEventEntity(
    accountId = accountId,
    id = id,
    calendarIdsJson = JSONArray(calendarIds.toList()).toString(),
    title = title,
    start = start,
    payloadJson = payloadJson,
)

private fun String.toStringSet(): Set<String> {
    val array = JSONArray(this)
    return buildSet {
        repeat(array.length()) { index -> add(array.getString(index)) }
    }
}
