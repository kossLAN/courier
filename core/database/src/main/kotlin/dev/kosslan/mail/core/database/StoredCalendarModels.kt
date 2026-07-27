package dev.kosslan.mail.core.database

/** Account-owned calendar metadata cached independently from Room. */
public data class StoredCalendar(
    public val accountId: String,
    public val id: String,
    public val name: String,
    public val description: String? = null,
    public val color: String? = null,
    public val isVisible: Boolean = true,
    public val isSubscribed: Boolean = true,
    public val isDefault: Boolean = false,
    public val sortOrder: Int = 0,
    public val myRightsJson: String = "{}",
)

/**
 * Normalized JSCalendar body cached under its owning JMAP account.
 *
 * [payloadJson] contains the complete opaque body with plural recurrence
 * properties. Extracted columns are only for stable observation and display.
 */
public data class StoredCalendarEvent(
    public val accountId: String,
    public val id: String,
    public val calendarIds: Set<String>,
    public val title: String,
    public val start: String,
    public val payloadJson: String,
)
