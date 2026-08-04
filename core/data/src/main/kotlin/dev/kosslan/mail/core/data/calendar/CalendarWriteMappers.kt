package dev.kosslan.mail.core.data.calendar

import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.DEFAULT_PARTICIPATION_STATUS
import java.time.Duration
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal fun CalendarEventDraft.toJson(
    uid: String? = null,
    organizerEmail: String? = null,
    includeCalendar: Boolean = true,
    includeRecurrence: Boolean = true,
): JsonObject = buildJsonObject {
    val isUpdate = uid == null
    put("@type", if (type == CalendarItemType.TASK) "Task" else "Event")
    uid?.let { put("uid", it) }
    if (includeCalendar) {
        put("calendarIds", buildJsonObject { put(calendar.id, true) })
    }
    put("title", title)
    // Like locations below: an update clears a removed value with an explicit
    // null, while a create omits the property — RFC 8620 forbids null values
    // inside /set create objects.
    putNullable("description", description, clearWithNull = isUpdate)
    putLocations(location, isUpdate = isUpdate)
    put("start", start.format(WIRE_LOCAL_DATE_TIME))
    put("duration", calendarDuration(durationMinutes, isAllDay))
    putNullable("timeZone", timeZone, clearWithNull = isUpdate)
    put("showWithoutTime", isAllDay)
    if (includeRecurrence) {
        val rule = recurrence
        if (rule == null) {
            if (uid == null) put("recurrenceRules", JsonArray(emptyList()))
        } else {
            put("recurrenceRules", JsonArray(listOf(rule.toJson())))
        }
    }
    if (type == CalendarItemType.TASK) {
        putNullable("progress", progress, clearWithNull = isUpdate)
        putNullable("due", due?.format(WIRE_LOCAL_DATE_TIME), clearWithNull = isUpdate)
        priority?.let { put("priority", it) }
        percentComplete?.let { put("percentComplete", it) }
    }
    if (reminderMinutesBefore.isNotEmpty()) {
        put("alerts", remindersJson(reminderMinutesBefore))
    } else if (uid == null) {
        put("alerts", JsonNull)
    }
    if (attendees.isNotEmpty()) {
        val organizer = requireNotNull(organizerEmail?.normalizedEmail()) {
            "An organizer email is required for meetings"
        }
        put("participants", participantsJson(organizer))
        put(
            "replyTo",
            buildJsonObject { put("imip", organizer.calendarAddress()) },
        )
    } else if (uid == null) {
        put("participants", JsonNull)
    }
}

/**
 * One primary named location; multi-location events authored elsewhere
 * collapse to a single entry when edited here. On updates an explicit null
 * clears a removed location so the round-trip converges; creates omit the
 * property entirely.
 */
private fun kotlinx.serialization.json.JsonObjectBuilder.putLocations(
    location: String?,
    isUpdate: Boolean,
) {
    val locationName = location?.trim()?.takeIf(String::isNotEmpty)
    if (locationName != null) {
        put(
            "locations",
            buildJsonObject {
                put(
                    "location",
                    buildJsonObject {
                        put("@type", "Location")
                        put("name", locationName)
                    },
                )
            },
        )
    } else if (isUpdate) {
        put("locations", JsonNull)
    }
}

private fun remindersJson(minutes: List<Int>): JsonObject = buildJsonObject {
    minutes.distinct().sorted().forEach { value ->
        put(
            "reminder-$value",
            buildJsonObject {
                put("@type", "Alert")
                put("action", "display")
                put(
                    "trigger",
                    buildJsonObject {
                        put("@type", "OffsetTrigger")
                        put("offset", reminderOffset(value))
                        put("relativeTo", "start")
                    },
                )
            },
        )
    }
}

private fun CalendarEventDraft.participantsJson(organizerEmail: String): JsonObject =
    buildJsonObject {
        val organizerId =
            organizerParticipantId?.takeIf { it.isNotBlank() } ?: ORGANIZER_PARTICIPANT_ID
        val participantIds =
            attendees.mapIndexed { index, attendee ->
                attendee.id?.takeIf { it.isNotBlank() } ?: "attendee-${index + 1}"
            }
        require(participantIds.distinct().size == participantIds.size) {
            "Calendar participant identifiers must be unique"
        }
        require(organizerId !in participantIds) {
            "Calendar organizer and attendee identifiers must be unique"
        }
        put(
            organizerId,
            buildJsonObject {
                put("@type", "Participant")
                put("calendarAddress", organizerEmail.calendarAddress())
                put("roles", buildJsonObject { put("owner", true) })
                put("participationStatus", "accepted")
            },
        )
        attendees.forEachIndexed { index, attendee ->
            val email = requireNotNull(attendee.email.normalizedEmail()) {
                "Calendar attendee email must not be blank"
            }
            put(
                participantIds[index],
                buildJsonObject {
                    put("@type", "Participant")
                    attendee.name?.takeIf { it.isNotBlank() }?.let { put("name", it.trim()) }
                    put("calendarAddress", email.calendarAddress())
                    put("roles", buildJsonObject { put("attendee", true) })
                    put(
                        "participationStatus",
                        attendee.participationStatus.ifBlank { DEFAULT_PARTICIPATION_STATUS },
                    )
                    put("expectReply", attendee.expectsReply)
                },
            )
        }
    }

private fun String.normalizedEmail(): String? =
    trim().removePrefix("mailto:").takeIf(String::isNotBlank)

private fun String.calendarAddress(): String = "mailto:$this"

private fun reminderOffset(minutes: Int): String {
    val duration = Duration.ofMinutes(minutes.coerceAtLeast(0).toLong()).toString()
    return if (minutes == 0) duration else "-$duration"
}

private fun calendarDuration(minutes: Long, allDay: Boolean): String {
    val positiveMinutes = minutes.coerceAtLeast(1)
    return if (allDay && positiveMinutes % MINUTES_PER_DAY == 0L) {
        "P${positiveMinutes / MINUTES_PER_DAY}D"
    } else {
        Duration.ofMinutes(positiveMinutes).toString()
    }
}

private fun kotlinx.serialization.json.JsonObjectBuilder.putNullable(
    name: String,
    value: String?,
    clearWithNull: Boolean,
) {
    if (value != null) {
        put(name, JsonPrimitive(value))
    } else if (clearWithNull) {
        put(name, JsonNull)
    }
}

private val WIRE_LOCAL_DATE_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")
private const val MINUTES_PER_DAY: Long = 1_440
private const val ORGANIZER_PARTICIPANT_ID: String = "owner"
