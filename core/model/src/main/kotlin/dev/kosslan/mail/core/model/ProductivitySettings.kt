package dev.kosslan.mail.core.model

import kotlinx.serialization.Serializable

/** Locale, date, and unified-inbox preferences. */
@Serializable
public data class GeneralSettings(
    public val languageTag: String? = null,
    public val dateFormat: DateFormat = DateFormat.SMART,
    public val timeFormat: TimeFormat = TimeFormat.TWENTY_FOUR_HOUR,
    public val includeGroupInUnifiedInbox: Boolean = false,
)

/** Contact-list presentation preferences. */
@Serializable
public data class ContactsSettings(public val groupByLetter: Boolean = true)

/** Calendar presentation and task preferences. */
@Serializable
public data class CalendarSettings(
    public val firstDayOfWeek: Int = 1,
    public val timeFormat: TimeFormat = TimeFormat.TWENTY_FOUR_HOUR,
    public val showTimeInMonth: Boolean = true,
    public val showWeekNumbers: Boolean = false,
    public val showTasksOnCalendar: Boolean = true,
)

/** Files list, grid, sort, and visibility preferences. */
@Serializable
public data class FilesSettings(
    public val folderLayout: FilesFolderLayout = FilesFolderLayout.INLINE,
    public val defaultViewMode: FilesViewMode = FilesViewMode.LIST,
    public val defaultSortKey: FilesSortKey = FilesSortKey.NAME,
    public val defaultSortDirection: SortDirection = SortDirection.ASCENDING,
    public val showIcons: Boolean = true,
    public val coloredIcons: Boolean = true,
    public val showThumbnails: Boolean = true,
    public val showHiddenFiles: Boolean = false,
)

/** Mail and calendar notification preferences. */
@Serializable
public data class NotificationSettings(
    public val sound: NotificationSound = NotificationSound.DEFAULT,
    public val emailEnabled: Boolean = true,
    public val emailSoundEnabled: Boolean = true,
    public val calendarEnabled: Boolean = true,
    public val calendarSoundEnabled: Boolean = true,
    public val parseCalendarInvitations: Boolean = true,
)

/** Download and export filename preferences. */
@Serializable
public data class DownloadSettings(
    public val emailExportTemplate: String = "{date} ({from}-{to}) {subject}",
    public val attachmentExportTemplate: String = "{filename}",
    public val spaceReplacement: SpaceReplacement = SpaceReplacement.KEEP,
    public val lowercase: Boolean = false,
    public val stripDiacritics: Boolean = false,
)

/** Persisted presentation state for the filters editor. */
@Serializable
public data class FilterUiSettings(public val expandedView: Boolean = false)
