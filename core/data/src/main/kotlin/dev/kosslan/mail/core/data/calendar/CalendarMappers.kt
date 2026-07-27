package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.database.StoredCalendar
import dev.kosslan.mail.core.database.StoredCalendarEvent
import dev.kosslan.mail.core.jmap.CalendarDto
import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipant
import dev.kosslan.mail.core.model.CalendarRecurrenceDay
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.model.CalendarRecurrenceRule
import dev.kosslan.mail.lib.jscalendar.eventTimeRange
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

internal fun CalendarDto.toStored(accountId: String): StoredCalendar = StoredCalendar(
    accountId = accountId,
    id = id,
    name = name,
    description = description,
    color = color,
    isVisible = isVisible,
    isSubscribed = isSubscribed,
    isDefault = isDefault,
    sortOrder = sortOrder,
    myRightsJson = myRights?.toString() ?: "{}",
)

internal fun StoredCalendar.toDomain(localAccountId: String, primaryAccountId: String): Calendar {
    val rights = Json.parseToJsonElement(myRightsJson).jsonObject
    return Calendar(
        key = CalendarKey(localAccountId, accountId, id),
        name = name,
        description = description,
        color = color,
        isVisible = isVisible,
        isDefault = isDefault,
        mayWrite =
            rights.boolean("mayWriteAll") ||
                rights.boolean("mayWriteOwn") ||
                rights.boolean("mayWrite"),
        isShared = accountId != primaryAccountId,
    )
}

internal fun JsonObject.toStoredEvent(accountId: String): StoredCalendarEvent = StoredCalendarEvent(
    accountId = accountId,
    id = requireString("id"),
    calendarIds =
        this["calendarIds"]
            ?.jsonObject
            ?.filterValues { value -> value.jsonPrimitive.booleanOrNull == true }
            ?.keys
            .orEmpty(),
    title = string("title").orEmpty(),
    start = requireString("start"),
    payloadJson = toString(),
)

internal fun StoredCalendarEvent.toLibEvent(): dev.kosslan.mail.lib.jscalendar.CalendarEvent {
    val event = Json.parseToJsonElement(payloadJson).jsonObject
    return dev.kosslan.mail.lib.jscalendar.CalendarEvent(
        id = id,
        uid = event.string("uid") ?: id,
        title = event.string("title").orEmpty(),
        start = event.requireString("start"),
        calendarIds = calendarIds.associateWith { true },
        duration = event.string("duration"),
        utcStart = event.string("utcStart"),
        utcEnd = event.string("utcEnd"),
        showWithoutTime = event.boolean("showWithoutTime"),
        timeZone = event.string("timeZone"),
        recurrenceRules = event.rules("recurrenceRules"),
        excludedRecurrenceRules = event.rules("excludedRecurrenceRules"),
        recurrenceOverrides = event.overrides(),
        recurrenceId = event.string("recurrenceId"),
    )
}

internal fun dev.kosslan.mail.lib.jscalendar.CalendarEvent.toDomain(
    stored: StoredCalendarEvent,
    localAccountId: String,
    deviceZone: ZoneId,
    currentUserEmails: Set<String> = emptySet(),
): CalendarEvent {
    val master = Json.parseToJsonElement(stored.payloadJson).jsonObject
    val raw =
        recurrenceId
            ?.let { id ->
                (master["recurrenceOverrides"] as? JsonObject)
                    ?.get(id) as? JsonObject
            }?.let { override -> JsonObject(master + override) }
            ?: master
    val time = eventTimeRange(this, deviceZone)
    return CalendarEvent(
        key = CalendarEventKey(localAccountId, stored.accountId, id),
        serverId = originalId ?: stored.id,
        uid = uid,
        calendarKeys = calendarIds.keys.mapTo(mutableSetOf()) {
            CalendarKey(localAccountId, stored.accountId, it)
        },
        title = title,
        description = raw.string("description"),
        location = raw.locationName(),
        localStart = LocalDateTime.parse(start),
        startInstant = time.start.toInstant(),
        endInstant = time.end.toInstant(),
        timeZone = timeZone,
        isAllDay = showWithoutTime,
        isOccurrence = originalId != null,
        type =
            if (raw.string("@type") == "Task") {
                CalendarItemType.TASK
            } else {
                CalendarItemType.EVENT
            },
        recurrence = raw.domainRecurrence(),
        progress = raw.string("progress"),
        due = raw.string("due")?.let(LocalDateTime::parse),
        priority = raw.int("priority"),
        percentComplete = raw.int("percentComplete"),
        reminderMinutesBefore = raw.reminders(),
        participants = raw.participants(currentUserEmails),
    )
}

/**
 * The entry our own writes use (key `"location"`), falling back to the first
 * named entry — the `locations` map is id-keyed with no defined primacy, so
 * "first" is arbitrary for foreign events. Extra locations stay in the
 * payload; unnamed (coordinate-only) entries are skipped.
 */
private fun JsonObject.locationName(): String? {
    val locations = this["locations"] as? JsonObject ?: return null
    return (locations["location"] as? JsonObject)?.string("name")
        ?: locations.values.firstNotNullOfOrNull { value ->
            (value as? JsonObject)?.string("name")
        }
}

private fun JsonObject.domainRecurrence(): CalendarRecurrenceRule? {
    val rule = rules("recurrenceRules").firstOrNull() ?: return null
    val frequency =
        CalendarRecurrenceFrequency.entries.firstOrNull {
            it.wireValue == rule.frequency
        }
    return frequency?.let {
        CalendarRecurrenceRule(
            frequency = it,
            interval = rule.interval,
            count = rule.count,
            until = rule.until?.let(LocalDateTime::parse),
            weekDays = rule.byDay.mapTo(mutableSetOf()) { selector -> selector.day },
            daySelectors =
                rule.byDay.map { selector ->
                    CalendarRecurrenceDay(selector.day, selector.nthOfPeriod)
                },
            months = rule.byMonth.toSet(),
            monthDays = rule.byMonthDay.toSet(),
            yearDays = rule.byYearDay.toSet(),
            weekNumbers = rule.byWeekNo.toSet(),
            hours = rule.byHour.toSet(),
            minutes = rule.byMinute.toSet(),
            seconds = rule.bySecond.toSet(),
            setPositions = rule.bySetPosition.toSet(),
        )
    }
}

private fun JsonObject.participants(currentUserEmails: Set<String>): List<CalendarParticipant> {
    val normalizedCurrent = currentUserEmails.mapNotNullTo(mutableSetOf(), String::emailAddress)
    return (this["participants"] as? JsonObject)
        ?.mapNotNull { (id, value) ->
            val participant = value as? JsonObject ?: return@mapNotNull null
            val roles = participant["roles"] as? JsonObject
            val email = participant.participantEmail()
            CalendarParticipant(
                id = id,
                name = participant.string("name"),
                email = email,
                participationStatus = participant.string("participationStatus"),
                isOrganizer =
                    roles?.boolean("owner") == true ||
                        roles?.boolean("chair") == true,
                isCurrentUser = email in normalizedCurrent,
                expectsReply = participant.boolean("expectReply"),
            )
        }.orEmpty()
}

private fun JsonObject.participantEmail(): String? = listOfNotNull(
    string("email")?.emailAddress(),
    string("calendarAddress")?.emailAddress(),
).firstOrNull()
    ?: (this["sendTo"] as? JsonObject)
        ?.values
        ?.firstNotNullOfOrNull { value -> value.jsonPrimitive.contentOrNull?.emailAddress() }

private fun String.emailAddress(): String? = trim()
    .replace(Regex("^mailto:", RegexOption.IGNORE_CASE), "")
    .lowercase()
    .takeIf(String::isNotBlank)
