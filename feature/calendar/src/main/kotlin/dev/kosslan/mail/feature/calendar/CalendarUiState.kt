package dev.kosslan.mail.feature.calendar

import dev.kosslan.mail.core.model.Calendar
import dev.kosslan.mail.core.model.CalendarEvent
import dev.kosslan.mail.core.model.CalendarEventDraft
import dev.kosslan.mail.core.model.CalendarItemType
import dev.kosslan.mail.core.model.CalendarKey
import dev.kosslan.mail.core.model.CalendarParticipationStatus
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.core.model.CalendarRecurrenceRule
import dev.kosslan.mail.core.model.RecurrenceEditScope
import dev.kosslan.mail.core.model.TimeFormat
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

internal enum class CalendarView {
    MONTH,
    YEAR,
}

/**
 * The month grid is home; the year overview opened from the title drills back
 * up to it. Single source of truth for back handling and the top-bar icon.
 */
internal fun drillUpTarget(view: CalendarView): CalendarView? =
    if (view == CalendarView.YEAR) CalendarView.MONTH else null

/** Calendar rendering preferences projected from [dev.kosslan.mail.core.model.CalendarSettings]. */
internal data class CalendarDisplayConfig(
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val timeFormat: TimeFormat = TimeFormat.TWENTY_FOUR_HOUR,
    val showWeekNumbers: Boolean = false,
    val showTimeInMonth: Boolean = true,
    val showTasks: Boolean = true,
)

/** One canonical user-facing message per failure kind. */
internal fun CalendarError.messageResource(): Int = when (this) {
    CalendarError.AUTHENTICATION -> R.string.calendar_error_authentication
    CalendarError.NETWORK -> R.string.calendar_error_network
    CalendarError.SERVER -> R.string.calendar_error_server
    CalendarError.STORAGE -> R.string.calendar_error_storage
    CalendarError.UNSUPPORTED -> R.string.calendar_error_unsupported
}

internal enum class CalendarError {
    AUTHENTICATION,
    NETWORK,
    SERVER,
    STORAGE,
    UNSUPPORTED,
}

internal data class CalendarUiState(
    val selectedDate: LocalDate = LocalDate.MIN,
    val view: CalendarView = CalendarView.MONTH,
    val display: CalendarDisplayConfig = CalendarDisplayConfig(),
    val searchQuery: String = "",
    val calendars: List<Calendar> = emptyList(),
    val visibleCalendars: Set<CalendarKey> = emptySet(),
    val events: List<CalendarEvent> = emptyList(),
    val editor: CalendarEditorUiState? = null,
    val scopeRequest: CalendarScopeRequest? = null,
    val isRefreshing: Boolean = false,
    val isMutating: Boolean = false,
    val error: CalendarError? = null,
)

internal data class CalendarEditorUiState(
    val original: CalendarEvent? = null,
    val type: CalendarItemType = CalendarItemType.EVENT,
    val calendar: CalendarKey,
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val startDate: String,
    val startTime: String,
    val durationMinutes: String = "60",
    val isAllDay: Boolean = false,
    val recurrenceFrequency: CalendarRecurrenceFrequency? = null,
    val recurrenceInterval: String = "1",
    val recurrenceWeekDays: Set<String> = emptySet(),
    val recurrenceMonthlyMode: CalendarMonthlyMode = CalendarMonthlyMode.DAY,
    val recurrenceMonthDay: String = "1",
    val recurrenceNth: String = "1",
    val recurrenceNthDay: String = "mo",
    val recurrenceMonth: String = "1",
    val recurrenceEnd: CalendarRecurrenceEnd = CalendarRecurrenceEnd.NEVER,
    val recurrenceUntilDate: String = "",
    val recurrenceCount: String = DEFAULT_RECURRENCE_COUNT,
    val attendees: String = "",
    val reminderMinutes: String = "",
    val progress: String = "",
    val validationError: CalendarEditorError? = null,
)

internal enum class CalendarEditorError {
    TITLE,
    DATE_TIME,
    DURATION,
    ATTENDEE,
    RECURRENCE,
}

internal enum class CalendarMonthlyMode {
    DAY,
    NTH,
}

internal enum class CalendarRecurrenceEnd {
    NEVER,
    ON,
    AFTER,
}

internal enum class CalendarMutationKind {
    UPDATE,
    DELETE,
}

internal data class CalendarScopeRequest(
    val event: CalendarEvent,
    val draft: CalendarEventDraft?,
    val kind: CalendarMutationKind,
)

internal sealed interface CalendarAction {
    data class ViewSelected(val view: CalendarView) : CalendarAction

    data class SearchChanged(val query: String) : CalendarAction

    data class DateSelected(val date: LocalDate) : CalendarAction

    /** Selects [date] and returns to the month grid (year-overview month tap). */
    data class DateActivated(val date: LocalDate) : CalendarAction

    data class CalendarVisibilityChanged(val key: CalendarKey, val visible: Boolean) :
        CalendarAction

    data class EventSelected(val event: CalendarEvent) : CalendarAction

    data class CreateRequested(val type: CalendarItemType, val start: LocalDateTime? = null) :
        CalendarAction

    data class EditRequested(val event: CalendarEvent) : CalendarAction

    data class EditorTitleChanged(val value: String) : CalendarAction

    data class EditorDescriptionChanged(val value: String) : CalendarAction

    data class EditorLocationChanged(val value: String) : CalendarAction

    data class EditorDateChanged(val value: String) : CalendarAction

    data class EditorTimeChanged(val value: String) : CalendarAction

    data class EditorDurationChanged(val value: String) : CalendarAction

    data class EditorAllDayChanged(val value: Boolean) : CalendarAction

    data class EditorCalendarChanged(val value: CalendarKey) : CalendarAction

    data class EditorRecurrenceChanged(val value: CalendarRecurrenceFrequency?) : CalendarAction

    data class EditorRecurrenceIntervalChanged(val value: String) : CalendarAction

    data class EditorRecurrenceWeekDayChanged(val day: String, val selected: Boolean) :
        CalendarAction

    data class EditorRecurrenceMonthlyModeChanged(val value: CalendarMonthlyMode) : CalendarAction

    data class EditorRecurrenceMonthDayChanged(val value: String) : CalendarAction

    data class EditorRecurrenceNthChanged(val value: String) : CalendarAction

    data class EditorRecurrenceNthDayChanged(val value: String) : CalendarAction

    data class EditorRecurrenceMonthChanged(val value: String) : CalendarAction

    data class EditorRecurrenceEndChanged(val value: CalendarRecurrenceEnd) : CalendarAction

    data class EditorRecurrenceUntilChanged(val value: String) : CalendarAction

    data class EditorRecurrenceCountChanged(val value: String) : CalendarAction

    data class EditorAttendeesChanged(val value: String) : CalendarAction

    data class EditorReminderChanged(val value: String) : CalendarAction

    data class EditorProgressChanged(val value: String) : CalendarAction

    data object SaveEditor : CalendarAction

    data object DismissEditor : CalendarAction

    data object DeleteRequested : CalendarAction

    data class ScopeSelected(val scope: RecurrenceEditScope) : CalendarAction

    data object DismissScope : CalendarAction

    data class RsvpRequested(val event: CalendarEvent, val status: CalendarParticipationStatus) :
        CalendarAction

    data object ImportRequested : CalendarAction

    data class ImportSelected(val bytes: ByteArray, val calendar: CalendarKey) : CalendarAction

    data object ImportFailed : CalendarAction

    data object Today : CalendarAction

    data object Refresh : CalendarAction

    data object DismissError : CalendarAction
}

internal sealed interface CalendarEffect {
    data class OpenEvent(val event: CalendarEvent) : CalendarEffect

    data class ChooseIcs(val calendar: CalendarKey) : CalendarEffect
}
