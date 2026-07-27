package dev.kosslan.mail.lib.jscalendar

/** Maps [format] to the Java date-time pattern used by calendar views. */
public fun timePattern(format: TimeFormat?): String =
    if (format == TimeFormat.TWELVE_HOUR) "h:mm a" else "HH:mm"

/** Stable palette used when a calendar has no server color. */
public val CALENDAR_COLOR_PALETTE: List<String> =
    listOf(
        "#3b82f6",
        "#22c55e",
        "#a855f7",
        "#f97316",
        "#ef4444",
        "#ec4899",
        "#14b8a6",
        "#6366f1",
    )

/** Returns a calendar's explicit color or a deterministic palette fallback. */
public fun getCalendarColor(calendar: Calendar?): String {
    val explicit = calendar?.color
    val fallbackIndex = Math.floorMod(calendar?.id?.hashCode() ?: 0, CALENDAR_COLOR_PALETTE.size)
    return explicit ?: CALENDAR_COLOR_PALETTE[fallbackIndex]
}
