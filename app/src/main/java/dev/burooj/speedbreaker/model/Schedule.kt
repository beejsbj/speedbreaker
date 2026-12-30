package dev.burooj.speedbreaker.model

import java.time.ZonedDateTime

internal const val MINUTES_PER_HOUR = 60
internal const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR

internal fun TimeWindow.isValid(): Boolean =
    startMinute in 0 until MINUTES_PER_DAY &&
        endMinute in 0..MINUTES_PER_DAY &&
        startMinute != endMinute

/** Whether the schedule applies at [local]. Null means always; an overnight window runs into the next day. */
internal fun WeeklySchedule?.isActiveAt(local: ZonedDateTime): Boolean {
    if (this == null) return true
    val minute = local.hour * MINUTES_PER_HOUR + local.minute
    val today = local.dayOfWeek.value
    val yesterday = if (today == 1) 7 else today - 1

    val todayWindow = days[today]
    if (todayWindow != null && todayWindow.isValid()) {
        if (todayWindow.startMinute < todayWindow.endMinute) {
            if (minute >= todayWindow.startMinute && minute < todayWindow.endMinute) return true
        } else if (minute >= todayWindow.startMinute) {
            return true
        }
    }

    val yesterdayWindow = days[yesterday]
    return yesterdayWindow != null &&
        yesterdayWindow.isValid() &&
        yesterdayWindow.startMinute > yesterdayWindow.endMinute &&
        minute < yesterdayWindow.endMinute
}

/**
 * The next moment after [from] when a window of this schedule opens, or null when it never does
 * (an empty week, or only invalid windows). Null schedules are always on and never "start".
 */
internal fun WeeklySchedule?.nextStartAfter(from: ZonedDateTime): ZonedDateTime? {
    if (this == null || days.isEmpty()) return null
    val rules = from.zone.rules
    // A clock jump can enter an already-started interval, in either direction.
    val clockStart = rules.nextTransition(from.toInstant())?.instant?.atZone(from.zone)
        ?.takeIf { isActiveAt(it) && !isActiveAt(it.minusNanos(1)) }
    // A gap can skip a whole window, so allow its next weekly occurrence too.
    for (offset in 0L..14L) {
        val date = from.toLocalDate().plusDays(offset)
        val window = days[date.dayOfWeek.value]?.takeIf { it.isValid() } ?: continue
        val requested = date.atStartOfDay().plusMinutes(window.startMinute.toLong())
        // No offsets in a gap. In a repeated hour, consider both occurrences in time order.
        for (zoneOffset in rules.getValidOffsets(requested)) {
            val start = ZonedDateTime.ofStrict(requested, zoneOffset, from.zone)
            if (start.isAfter(from)) return if (clockStart != null && clockStart.isBefore(start)) clockStart else start
        }
    }
    return clockStart
}
