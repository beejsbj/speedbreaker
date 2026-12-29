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
    // A clock change can skip a whole window, so allow its next weekly occurrence too.
    for (offset in 0L..14L) {
        val date = from.toLocalDate().plusDays(offset)
        val window = days[date.dayOfWeek.value]?.takeIf { it.isValid() } ?: continue
        val requested = date.atStartOfDay().plusMinutes(window.startMinute.toLong())
        val transition = from.zone.rules.getTransition(requested)
        // A start in a gap takes effect when the clock jumps, if the window is still open.
        val localStart = if (transition?.isGap == true) transition.dateTimeAfter else requested
        val start = localStart.atZone(from.zone)
        if (start.isAfter(from) && isActiveAt(start)) return start
    }
    return null
}
