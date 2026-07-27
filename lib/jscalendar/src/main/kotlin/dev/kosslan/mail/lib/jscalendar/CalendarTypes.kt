package dev.kosslan.mail.lib.jscalendar

/** Calendar metadata needed by pure calendar presentation logic. */
public data class Calendar(
    public val id: String,
    public val name: String = "",
    public val color: String? = null,
)

/** One JSCalendar weekday selector. */
public data class RecurrenceDay(public val day: String, public val nthOfPeriod: Int? = null)

/** Normalized recurrence rule used by the client-side expansion engine. */
public data class RecurrenceRule(
    public val frequency: String,
    public val interval: Int = 1,
    public val count: Int? = null,
    public val until: String? = null,
    public val byDay: List<RecurrenceDay> = emptyList(),
    public val byMonth: List<String> = emptyList(),
    public val byMonthDay: List<Int> = emptyList(),
    public val byYearDay: List<Int> = emptyList(),
    public val byWeekNo: List<Int> = emptyList(),
    public val byHour: List<Int> = emptyList(),
    public val byMinute: List<Int> = emptyList(),
    public val bySecond: List<Int> = emptyList(),
    public val bySetPosition: List<Int> = emptyList(),
    public val firstDayOfWeek: String? = null,
    public val rscale: String? = null,
    public val skip: String? = null,
)

/** Fields supported by a single recurrence override. */
public data class RecurrenceOverride(
    public val excluded: Boolean = false,
    public val title: String? = null,
    public val start: String? = null,
    public val duration: String? = null,
    public val utcStart: String? = null,
    public val utcEnd: String? = null,
    public val timeZone: String? = null,
    public val showWithoutTime: Boolean? = null,
)

/** Pure-JVM calendar event representation used during expansion and layout. */
public data class CalendarEvent(
    public val id: String,
    public val uid: String,
    public val title: String,
    public val start: String,
    public val calendarIds: Map<String, Boolean>,
    public val duration: String? = null,
    public val utcStart: String? = null,
    public val utcEnd: String? = null,
    public val showWithoutTime: Boolean = false,
    public val timeZone: String? = null,
    public val recurrenceRules: List<RecurrenceRule> = emptyList(),
    public val excludedRecurrenceRules: List<RecurrenceRule> = emptyList(),
    public val recurrenceOverrides: Map<String, RecurrenceOverride> = emptyMap(),
    public val recurrenceId: String? = null,
    public val originalId: String? = null,
)

/** Offset trigger retained from a JSCalendar alert. */
public data class CalendarTrigger(public val offset: String?)

/** Display alert retained from a JSCalendar event. */
public data class CalendarAlert(public val trigger: CalendarTrigger, public val action: String)

/** User-facing alert lead time in minutes before the event. */
public data class Reminder(public val minutesBefore: Int)
