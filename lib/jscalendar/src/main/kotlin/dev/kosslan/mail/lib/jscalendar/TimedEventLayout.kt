package dev.kosslan.mail.lib.jscalendar

import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** One positioned event in a timed day grid. */
public data class TimedEventLayout(
    public val event: CalendarEvent,
    public val column: Int,
    public val totalColumns: Int,
    public val startMinutes: Int,
    public val endMinutes: Int,
)

/** Packs overlapping timed events into the minimum number of stable columns. */
public fun layoutOverlappingEvents(
    events: List<CalendarEvent>,
    day: LocalDate,
    deviceZone: ZoneId = ZoneId.systemDefault(),
): List<TimedEventLayout> {
    val inputs =
        events
            .filterNot(CalendarEvent::showWithoutTime)
            .mapNotNull { event -> event.timedBounds(day, deviceZone) }
            .sortedWith(
                compareBy<TimedLayoutInput>(TimedLayoutInput::startMinutes)
                    .thenByDescending { it.endMinutes - it.startMinutes },
            )
    val result = mutableListOf<MutableTimedLayout>()
    var columns = mutableListOf<Int>()
    var clusterStart = 0
    var clusterMaxEnd = 0
    fun flushCluster() {
        for (index in clusterStart until result.size) {
            result[index].totalColumns = columns.size
        }
    }
    inputs.forEach { input ->
        if (columns.isNotEmpty() && input.startMinutes >= clusterMaxEnd) {
            flushCluster()
            clusterStart = result.size
            columns = mutableListOf()
            clusterMaxEnd = 0
        }
        val reusable = columns.indexOfFirst { end -> end <= input.startMinutes }
        val column =
            if (reusable >= 0) {
                columns[reusable] = input.endMinutes
                reusable
            } else {
                columns += input.endMinutes
                columns.lastIndex
            }
        result += MutableTimedLayout(input, column)
        clusterMaxEnd = maxOf(clusterMaxEnd, input.endMinutes)
    }
    flushCluster()
    return result.map(MutableTimedLayout::toPublic)
}

private data class TimedLayoutInput(
    val event: CalendarEvent,
    val startMinutes: Int,
    val endMinutes: Int,
)

private data class MutableTimedLayout(
    val input: TimedLayoutInput,
    val column: Int,
    var totalColumns: Int = 0,
) {
    fun toPublic(): TimedEventLayout = TimedEventLayout(
        event = input.event,
        column = column,
        totalColumns = totalColumns,
        startMinutes = input.startMinutes,
        endMinutes = input.endMinutes,
    )
}

private fun CalendarEvent.timedBounds(day: LocalDate, zone: ZoneId): TimedLayoutInput? {
    val range = eventTimeRange(this, zone)
    val dayStart = day.atStartOfDay(zone)
    val nextDay = day.plusDays(1).atStartOfDay(zone)
    if (range.end <= dayStart || range.start >= nextDay) return null
    val clippedStart = maxOf(range.start, dayStart)
    val clippedEnd = minOf(range.end, nextDay)
    return TimedLayoutInput(
        event = this,
        startMinutes = ChronoUnit.MINUTES.between(dayStart, clippedStart).toInt().coerceAtLeast(0),
        endMinutes = ChronoUnit.MINUTES.between(
            dayStart,
            clippedEnd,
        ).toInt().coerceAtMost(DAY_MINUTES),
    )
}

private const val DAY_MINUTES = 24 * 60
