package dev.kosslan.mail.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.kosslan.mail.core.model.AppSettings
import dev.kosslan.mail.core.model.CalendarSettings
import dev.kosslan.mail.core.model.TimeFormat

@Composable
internal fun CalendarSettingsPane(
    settings: AppSettings,
    onBack: () -> Unit,
    onApply: (SettingsMutation) -> Unit,
    hasError: Boolean = false,
    onDismissError: () -> Unit = {},
) {
    val current = settings.calendar
    PreferencePaneScaffold(
        titleResource = R.string.settings_calendar,
        onBack = onBack,
        hasError = hasError,
        onDismissError = onDismissError,
    ) {
        PreferenceSection(stringResource(R.string.settings_calendar_section_format)) {
            FirstDayChoice(current, onApply)
            PreferenceDivider()
            TimeFormatChoice(current, onApply)
        }
        PreferenceSection(stringResource(R.string.settings_calendar_section_month)) {
            PreferenceSwitch(
                label = stringResource(R.string.settings_calendar_week_numbers),
                checked = current.showWeekNumbers,
                onCheckedChange = { enabled ->
                    onApply(SettingsMutation.Calendar(current.copy(showWeekNumbers = enabled)))
                },
                description =
                    stringResource(R.string.settings_calendar_week_numbers_description),
            )
            PreferenceSwitch(
                label = stringResource(R.string.settings_calendar_show_time),
                checked = current.showTimeInMonth,
                onCheckedChange = { enabled ->
                    onApply(SettingsMutation.Calendar(current.copy(showTimeInMonth = enabled)))
                },
                description = stringResource(R.string.settings_calendar_show_time_description),
            )
            PreferenceSwitch(
                label = stringResource(R.string.settings_calendar_show_tasks),
                checked = current.showTasksOnCalendar,
                onCheckedChange = { enabled ->
                    onApply(
                        SettingsMutation.Calendar(current.copy(showTasksOnCalendar = enabled)),
                    )
                },
                description = stringResource(R.string.settings_calendar_show_tasks_description),
            )
        }
    }
}

@Composable
private fun FirstDayChoice(current: CalendarSettings, onApply: (SettingsMutation) -> Unit) {
    val options =
        listOf(
            MONDAY_VALUE to stringResource(R.string.settings_calendar_first_day_monday),
            SATURDAY_VALUE to stringResource(R.string.settings_calendar_first_day_saturday),
            SUNDAY_VALUE to stringResource(R.string.settings_calendar_first_day_sunday),
        )
    PreferenceChoice(
        title = stringResource(R.string.settings_calendar_first_day),
        options = options.map { it.second },
        selectedIndex =
            options.indexOfFirst { it.first == current.firstDayOfWeek }.coerceAtLeast(0),
        onSelect = { index ->
            onApply(
                SettingsMutation.Calendar(current.copy(firstDayOfWeek = options[index].first)),
            )
        },
    )
}

@Composable
private fun TimeFormatChoice(current: CalendarSettings, onApply: (SettingsMutation) -> Unit) {
    val options =
        listOf(
            TimeFormat.TWENTY_FOUR_HOUR to
                stringResource(R.string.settings_calendar_time_twenty_four_hour),
            TimeFormat.TWELVE_HOUR to
                stringResource(R.string.settings_calendar_time_twelve_hour),
        )
    PreferenceChoice(
        title = stringResource(R.string.settings_calendar_time_format),
        options = options.map { it.second },
        selectedIndex = options.indexOfFirst { it.first == current.timeFormat }.coerceAtLeast(0),
        onSelect = { index ->
            onApply(SettingsMutation.Calendar(current.copy(timeFormat = options[index].first)))
        },
    )
}

/** [java.time.DayOfWeek] numbering: 1 = Monday … 7 = Sunday. */
private const val MONDAY_VALUE: Int = 1
private const val SATURDAY_VALUE: Int = 6
private const val SUNDAY_VALUE: Int = 7
