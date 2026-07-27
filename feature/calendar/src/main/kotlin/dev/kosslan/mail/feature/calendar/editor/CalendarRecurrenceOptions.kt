package dev.kosslan.mail.feature.calendar.editor

import androidx.annotation.StringRes
import dev.kosslan.mail.core.model.CalendarRecurrenceFrequency
import dev.kosslan.mail.feature.calendar.CalendarMonthlyMode
import dev.kosslan.mail.feature.calendar.CalendarRecurrenceEnd
import dev.kosslan.mail.feature.calendar.R

internal fun CalendarRecurrenceFrequency.labelResource(): Int = when (this) {
    CalendarRecurrenceFrequency.DAILY -> R.string.calendar_recurrence_daily
    CalendarRecurrenceFrequency.WEEKLY -> R.string.calendar_recurrence_weekly
    CalendarRecurrenceFrequency.MONTHLY -> R.string.calendar_recurrence_monthly
    CalendarRecurrenceFrequency.YEARLY -> R.string.calendar_recurrence_yearly
}

internal fun CalendarMonthlyMode.labelResource(): Int = when (this) {
    CalendarMonthlyMode.DAY -> R.string.calendar_recurrence_on_day
    CalendarMonthlyMode.NTH -> R.string.calendar_recurrence_on_nth
}

internal fun CalendarRecurrenceEnd.labelResource(): Int = when (this) {
    CalendarRecurrenceEnd.NEVER -> R.string.calendar_recurrence_never
    CalendarRecurrenceEnd.ON -> R.string.calendar_recurrence_on_date
    CalendarRecurrenceEnd.AFTER -> R.string.calendar_recurrence_after_count
}

internal data class WeekDay(val wireValue: String, @param:StringRes val label: Int)

internal data class NthValue(val value: Int, @param:StringRes val label: Int)

internal val WEEK_DAYS: List<WeekDay> =
    listOf(
        WeekDay("mo", R.string.calendar_weekday_monday_short),
        WeekDay("tu", R.string.calendar_weekday_tuesday_short),
        WeekDay("we", R.string.calendar_weekday_wednesday_short),
        WeekDay("th", R.string.calendar_weekday_thursday_short),
        WeekDay("fr", R.string.calendar_weekday_friday_short),
        WeekDay("sa", R.string.calendar_weekday_saturday_short),
        WeekDay("su", R.string.calendar_weekday_sunday_short),
    )

internal val NTH_VALUES: List<NthValue> =
    listOf(
        NthValue(1, R.string.calendar_nth_first),
        NthValue(2, R.string.calendar_nth_second),
        NthValue(3, R.string.calendar_nth_third),
        NthValue(4, R.string.calendar_nth_fourth),
        NthValue(-1, R.string.calendar_nth_last),
    )
