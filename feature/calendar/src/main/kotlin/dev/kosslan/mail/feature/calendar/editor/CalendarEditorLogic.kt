package dev.kosslan.mail.feature.calendar.editor

import dev.kosslan.mail.core.model.CalendarAttendeeDraft
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.DEFAULT_PARTICIPATION_STATUS
import dev.kosslan.mail.feature.calendar.CalendarEditorError
import dev.kosslan.mail.feature.calendar.CalendarEditorUiState
import dev.kosslan.mail.feature.calendar.DAYS_PER_WEEK
import dev.kosslan.mail.feature.calendar.DEFAULT_EVENT_START
import java.time.DateTimeException
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal fun newCalendarEditor(
    type: CalendarItemType,
    calendar: CalendarKey,
    date: LocalDate,
    time: LocalTime? = null,
): CalendarEditorUiState = CalendarEditorUiState(
    type = type,
    calendar = calendar,
    startDate = date.toString(),
    startTime = (time ?: DEFAULT_EVENT_START).format(TIME_FORMAT),
    recurrenceWeekDays = setOf(date.dayOfWeek.wireValue()),
    recurrenceMonthDay = date.dayOfMonth.toString(),
    recurrenceNth =
        ((date.dayOfMonth - 1) / DAYS_PER_WEEK + 1)
            .coerceAtMost(MAX_POSITIVE_NTH)
            .toString(),
    recurrenceNthDay = date.dayOfWeek.wireValue(),
    recurrenceMonth = date.monthValue.toString(),
    recurrenceUntilDate = date.plusYears(1).toString(),
)

internal fun CalendarEvent.toCalendarEditor(): CalendarEditorUiState {
    val recurrenceEditor = recurrenceEditorInitial()
    return CalendarEditorUiState(
        original = this,
        type = type,
        calendar = calendarKeys.first(),
        title = title,
        description = description.orEmpty(),
        location = location.orEmpty(),
        startDate = localStart.toLocalDate().toString(),
        startTime = localStart.toLocalTime().format(TIME_FORMAT),
        durationMinutes =
            Duration
                .between(startInstant, endInstant)
                .toMinutes()
                .coerceAtLeast(1)
                .toString(),
        isAllDay = isAllDay,
        recurrenceFrequency = recurrence?.frequency,
        recurrenceInterval = recurrence?.interval?.toString() ?: "1",
        recurrenceWeekDays = recurrenceEditor.weekDays,
        recurrenceMonthlyMode = recurrenceEditor.monthlyMode,
        recurrenceMonthDay = recurrenceEditor.monthDay,
        recurrenceNth = recurrenceEditor.nth,
        recurrenceNthDay = recurrenceEditor.nthDay,
        recurrenceMonth = recurrenceEditor.month,
        recurrenceEnd = recurrenceEditor.end,
        recurrenceUntilDate = recurrenceEditor.untilDate,
        recurrenceCount = recurrenceEditor.count,
        attendees =
            participants
                .filterNot { it.isOrganizer }
                .mapNotNull { it.email }
                .joinToString(),
        reminderMinutes = reminderMinutesBefore.firstOrNull()?.toString().orEmpty(),
        progress = progress.orEmpty(),
    )
}

internal sealed interface EditorDraftResult {
    data class Valid(val draft: CalendarEventDraft) : EditorDraftResult

    data class Invalid(val error: CalendarEditorError) : EditorDraftResult
}

internal fun CalendarEditorUiState.toDraft(): EditorDraftResult {
    val start = parsedStart()
    val duration = durationMinutes.toLongOrNull()
    val parsedAttendees = attendees.toAttendees()
    val error =
        when {
            title.isBlank() -> CalendarEditorError.TITLE
            start == null -> CalendarEditorError.DATE_TIME
            duration == null || duration <= 0 -> CalendarEditorError.DURATION
            parsedAttendees == null -> CalendarEditorError.ATTENDEE
            !validRecurrence() -> CalendarEditorError.RECURRENCE
            else -> null
        }
    return if (error != null) {
        EditorDraftResult.Invalid(error)
    } else {
        EditorDraftResult.Valid(
            buildDraft(
                start = checkNotNull(start),
                duration = checkNotNull(duration),
                parsedAttendees = checkNotNull(parsedAttendees),
            ),
        )
    }
}

private fun CalendarEditorUiState.buildDraft(
    start: LocalDateTime,
    duration: Long,
    parsedAttendees: List<CalendarAttendeeDraft>,
): CalendarEventDraft = CalendarEventDraft(
    calendar = calendar,
    title = title.trim(),
    description = description.trim().ifBlank { null },
    location = location.trim().ifBlank { null },
    start = start,
    durationMinutes = duration,
    timeZone = original?.timeZone,
    isAllDay = isAllDay,
    type = type,
    recurrence = recurrence(start),
    progress = progress.trim().ifBlank { null },
    due = if (type == CalendarItemType.TASK) start else null,
    reminderMinutesBefore =
        reminderMinutes
            .toIntOrNull()
            ?.takeIf { it >= 0 }
            ?.let(::listOf)
            .orEmpty(),
    attendees = mergeAttendeeMetadata(parsedAttendees),
    organizerParticipantId =
        original
            ?.participants
            ?.firstOrNull { it.isOrganizer }
            ?.id,
)

private fun CalendarEditorUiState.parsedStart(): LocalDateTime? = try {
    LocalDateTime.of(
        LocalDate.parse(startDate),
        if (isAllDay) LocalTime.MIDNIGHT else LocalTime.parse(startTime),
    )
} catch (_: DateTimeException) {
    null
}

/** Formats a picker result into the editor's canonical HH:mm field value. */
internal fun editorTimeValue(time: LocalTime): String = time.format(TIME_FORMAT)

private fun String.toAttendees(): List<CalendarAttendeeDraft>? {
    val addresses =
        split(',', ';', '\n')
            .map(String::trim)
            .filter(String::isNotBlank)
    if (addresses.any { address -> !address.isEmailAddress() }) return null
    return addresses.distinctBy(String::lowercase).map { email ->
        CalendarAttendeeDraft(email = email)
    }
}

private fun CalendarEditorUiState.mergeAttendeeMetadata(
    parsedAttendees: List<CalendarAttendeeDraft>,
): List<CalendarAttendeeDraft> {
    val existing =
        original
            ?.participants
            ?.filterNot { it.isOrganizer }
            ?.mapNotNull { participant ->
                participant.email?.lowercase()?.let { it to participant }
            }?.toMap()
            .orEmpty()
    return parsedAttendees.map { attendee ->
        val participant = existing[attendee.email.lowercase()] ?: return@map attendee
        attendee.copy(
            id = participant.id,
            name = participant.name,
            participationStatus =
                participant.participationStatus ?: DEFAULT_PARTICIPATION_STATUS,
            expectsReply = participant.expectsReply,
        )
    }
}

private fun String.isEmailAddress(): Boolean =
    substringBefore('@').isNotBlank() && substringAfter('@', "").contains('.')

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
