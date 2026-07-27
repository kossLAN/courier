package dev.kosslan.mail.core.model

import java.time.Instant
import java.time.LocalDateTime

/** JSCalendar participationStatus for an invitee who has not responded yet. */
public const val DEFAULT_PARTICIPATION_STATUS: String = "needs-action"

/**
 * Account-qualified identifier for a JMAP calendar.
 *
 * Both accounts are needed. [localAccountId] names the signed-in account whose
 * session owns the calendar and decides which session a read or write is routed
 * to; [accountId] is the JMAP account holding it, which is that session's
 * primary account or one shared with it. Two signed-in accounts on different
 * servers routinely report the same JMAP account id, so the JMAP id alone does
 * not identify a calendar across the unified surface.
 */
public data class CalendarKey(
    public val localAccountId: String,
    public val accountId: String,
    public val id: String,
) {
    /** Stable string form suitable for navigation and visibility state. */
    override fun toString(): String = "$localAccountId:$accountId:$id"
}

/** Account-qualified identifier for a raw event or expanded occurrence. */
public data class CalendarEventKey(
    public val localAccountId: String,
    public val accountId: String,
    public val id: String,
) {
    /** Stable string form suitable for Compose item keys. */
    override fun toString(): String = "$localAccountId:$accountId:$id"
}

/** Calendar metadata exposed to feature modules. */
public data class Calendar(
    public val key: CalendarKey,
    public val name: String,
    public val description: String? = null,
    public val color: String? = null,
    public val isVisible: Boolean = true,
    public val isDefault: Boolean = false,
    public val mayWrite: Boolean = false,
    public val isShared: Boolean = false,
)

/** Half-open local date-time range requested by a calendar view. */
public data class CalendarRange(
    public val start: LocalDateTime,
    public val endExclusive: LocalDateTime,
) {
    init {
        require(endExclusive > start) { "Calendar range must have positive duration" }
    }
}

/** Event or task kind carried by a JSCalendar object. */
public enum class CalendarItemType {
    /** Scheduled calendar event. */
    EVENT,

    /** JSCalendar task. */
    TASK,
}

/** Scope offered when changing one occurrence in a recurring series. */
public enum class RecurrenceEditScope {
    /** Change only the selected occurrence through a recurrence override. */
    THIS,

    /** Split the series so the change applies from the selected occurrence onward. */
    THIS_AND_FUTURE,

    /** Change the complete mutable recurrence master. */
    ALL,
}

/** Recurrence frequencies supported by the native event editor. */
public enum class CalendarRecurrenceFrequency(public val wireValue: String) {
    /** Repeat every number of days. */
    DAILY("daily"),

    /** Repeat every number of weeks. */
    WEEKLY("weekly"),

    /** Repeat every number of months. */
    MONTHLY("monthly"),

    /** Repeat every number of years. */
    YEARLY("yearly"),
}

/** One JSCalendar weekday selector retained by the native editor. */
public data class CalendarRecurrenceDay(
    public val day: String,
    public val nthOfPeriod: Int? = null,
)

/** Editable recurrence rule shared between the data and feature layers. */
public data class CalendarRecurrenceRule(
    public val frequency: CalendarRecurrenceFrequency,
    public val interval: Int = 1,
    public val count: Int? = null,
    public val until: LocalDateTime? = null,
    public val weekDays: Set<String> = emptySet(),
    public val daySelectors: List<CalendarRecurrenceDay> = emptyList(),
    public val months: Set<String> = emptySet(),
    public val monthDays: Set<Int> = emptySet(),
    public val yearDays: Set<Int> = emptySet(),
    public val weekNumbers: Set<Int> = emptySet(),
    public val hours: Set<Int> = emptySet(),
    public val minutes: Set<Int> = emptySet(),
    public val seconds: Set<Int> = emptySet(),
    public val setPositions: Set<Int> = emptySet(),
)

/** Participation states available for an invitation response. */
public enum class CalendarParticipationStatus(public val wireValue: String) {
    /** Attend the event. */
    ACCEPTED("accepted"),

    /** Do not attend the event. */
    DECLINED("declined"),

    /** Tentatively attend the event. */
    TENTATIVE("tentative"),
}

/** One attendee entered in the native event editor. */
public data class CalendarAttendeeDraft(
    public val id: String? = null,
    public val name: String? = null,
    public val email: String,
    public val participationStatus: String = "needs-action",
    public val expectsReply: Boolean = true,
)

/** Display and RSVP metadata for one JSCalendar participant. */
public data class CalendarParticipant(
    public val id: String,
    public val name: String? = null,
    public val email: String? = null,
    public val participationStatus: String? = null,
    public val isOrganizer: Boolean = false,
    public val isCurrentUser: Boolean = false,
    public val expectsReply: Boolean = false,
)

/** Editable event or task fields accepted by the calendar data boundary. */
public data class CalendarEventDraft(
    public val calendar: CalendarKey,
    public val title: String,
    public val description: String? = null,
    /**
     * Single primary location name. Saving a draft rewrites the event's
     * JSCalendar `locations` map to this one entry, so multi-location events
     * authored elsewhere lose their extra entries when edited here.
     */
    public val location: String? = null,
    public val start: LocalDateTime,
    public val durationMinutes: Long = 60,
    public val timeZone: String? = null,
    public val isAllDay: Boolean = false,
    public val type: CalendarItemType = CalendarItemType.EVENT,
    public val recurrence: CalendarRecurrenceRule? = null,
    public val progress: String? = null,
    public val due: LocalDateTime? = null,
    public val priority: Int? = null,
    public val percentComplete: Int? = null,
    public val reminderMinutesBefore: List<Int> = emptyList(),
    public val attendees: List<CalendarAttendeeDraft> = emptyList(),
    public val organizerParticipantId: String? = null,
)

/**
 * Display-ready calendar occurrence backed by one mutable server event.
 *
 * [key] identifies this rendered occurrence while [serverId] always identifies
 * the raw event accepted by CalendarEvent/set.
 */
public data class CalendarEvent(
    public val key: CalendarEventKey,
    public val serverId: String,
    public val uid: String,
    public val calendarKeys: Set<CalendarKey>,
    public val title: String,
    public val description: String? = null,
    /** Primary named entry of the JSCalendar `locations` map; extras stay server-side. */
    public val location: String? = null,
    public val localStart: LocalDateTime,
    public val startInstant: Instant,
    public val endInstant: Instant,
    public val timeZone: String? = null,
    public val isAllDay: Boolean = false,
    public val isOccurrence: Boolean = false,
    public val isReadOnly: Boolean = false,
    public val type: CalendarItemType = CalendarItemType.EVENT,
    public val recurrence: CalendarRecurrenceRule? = null,
    public val progress: String? = null,
    public val due: LocalDateTime? = null,
    public val priority: Int? = null,
    public val percentComplete: Int? = null,
    public val reminderMinutesBefore: List<Int> = emptyList(),
    public val participants: List<CalendarParticipant> = emptyList(),
)
