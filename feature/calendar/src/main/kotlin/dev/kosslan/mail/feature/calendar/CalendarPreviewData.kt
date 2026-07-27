package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventKey
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.model.CalendarRecurrenceRule
import dev.kosslan.mail.core.model.TimeFormat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

internal fun previewCalendarState(): CalendarUiState {
    // Two signed-in accounts, so the preview shows the unified calendar the
    // screen actually renders rather than a single account's.
    val personal = CalendarKey("personal-account", "acc-1", "personal")
    val team = CalendarKey("work-account", "acc-shared", "team")
    return CalendarUiState(
        selectedDate = PREVIEW_DATE,
        // Goldens were recorded with 12-hour labels; keep preview rendering pinned to them.
        display = CalendarDisplayConfig(timeFormat = TimeFormat.TWELVE_HOUR),
        calendars =
            listOf(
                Calendar(
                    personal,
                    "Personal",
                    color = "#3b82f6",
                    isDefault = true,
                    mayWrite = true,
                ),
                Calendar(
                    team,
                    "Design team",
                    color = "#ef4444",
                    isShared = true,
                    mayWrite = true,
                ),
            ),
        visibleCalendars = setOf(personal, team),
        events = previewEvents(personal, team),
    )
}

private fun previewEvents(personal: CalendarKey, team: CalendarKey): List<CalendarEvent> = listOf(
    previewEvent(
        id = "standup",
        calendar = team,
        title = "Design stand-up",
        localStart = "2026-07-23T09:30:00",
        start = "2026-07-23T13:30:00Z",
        recurring = true,
    ).copy(location = "Studio 4"),
    previewEvent(
        id = "review",
        calendar = personal,
        title = "Portfolio review",
        localStart = "2026-07-23T10:00:00",
        start = "2026-07-23T14:00:00Z",
    ),
    previewEvent(
        id = "offsite",
        calendar = team,
        title = "Team offsite",
        localStart = "2026-07-23T00:00:00",
        start = "2026-07-23T04:00:00Z",
        allDay = true,
    ),
    previewEvent(
        id = "lunch",
        calendar = personal,
        title = "Lunch with Morgan",
        localStart = "2026-07-23T12:00:00",
        start = "2026-07-23T16:00:00Z",
    ),
    previewEvent(
        id = "planning",
        calendar = team,
        title = "Quarterly planning",
        localStart = "2026-07-27T14:00:00",
        start = "2026-07-27T18:00:00Z",
    ),
    previewEvent(
        id = "dentist",
        calendar = personal,
        title = "Dentist",
        localStart = "2026-07-31T08:00:00",
        start = "2026-07-31T12:00:00Z",
    ),
)

private fun previewEvent(
    id: String,
    calendar: CalendarKey,
    title: String,
    localStart: String,
    start: String,
    recurring: Boolean = false,
    allDay: Boolean = false,
): CalendarEvent {
    val startInstant = Instant.parse(start)
    val durationSeconds =
        if (allDay) PREVIEW_ALL_DAY_SECONDS else PREVIEW_EVENT_SECONDS
    return CalendarEvent(
        key = CalendarEventKey(calendar.localAccountId, calendar.accountId, id),
        serverId = id,
        uid = "uid-$id",
        calendarKeys = setOf(calendar),
        title = title,
        description = "Bring notes and action items.",
        localStart = LocalDateTime.parse(localStart),
        startInstant = startInstant,
        endInstant = startInstant.plusSeconds(durationSeconds),
        timeZone = "America/New_York",
        isAllDay = allDay,
        isOccurrence = recurring,
        recurrence =
            if (recurring) {
                CalendarRecurrenceRule(CalendarRecurrenceFrequency.WEEKLY)
            } else {
                null
            },
        reminderMinutesBefore = listOf(PREVIEW_REMINDER_MINUTES),
    )
}

/** Deterministic "today" for previews and goldens; pairs with [previewCalendarState]. */
internal val PREVIEW_TODAY: LocalDate = LocalDate.of(2026, 7, 23)

private val PREVIEW_DATE: LocalDate = LocalDate.of(2026, 7, 23)
private const val PREVIEW_EVENT_SECONDS: Long = 3_600
private const val PREVIEW_ALL_DAY_SECONDS: Long = 86_400
private const val PREVIEW_REMINDER_MINUTES: Int = 15
