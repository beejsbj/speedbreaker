package dev.burooj.speedbreaker.model

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleContinuityTest {
    private val monday = ZonedDateTime.parse("2026-09-14T00:00:00Z")
    private val allDay = TimeWindow(0, 1440)
    private val allWeek = WeeklySchedule((1..7).associateWith { allDay })

    @Test
    fun `both endpoints must be active including a zero length interval`() {
        val schedule = WeeklySchedule(mapOf(1 to TimeWindow(60, 120)))
        val start = monday.plusHours(1)
        val end = monday.plusHours(2)

        assertTrue(schedule.isContinuouslyActive(start, start))
        assertTrue(schedule.isContinuouslyActive(start, end.minusNanos(1)))
        assertFalse(schedule.isContinuouslyActive(start.minusNanos(1), start))
        assertFalse(schedule.isContinuouslyActive(start, end))
        assertFalse(schedule.isContinuouslyActive(end, end))
        assertFalse(WeeklySchedule().isContinuouslyActive(start, start))
    }

    @Test
    fun `an unsampled minute at midnight breaks continuity despite two active readings`() {
        val from = monday.plusDays(1).minusNanos(1)
        val through = monday.plusDays(1).plusMinutes(1)
        val gap = WeeklySchedule(mapOf(1 to allDay, 2 to TimeWindow(1, 1440)))
        val adjacent = WeeklySchedule(mapOf(1 to allDay, 2 to allDay))

        assertFalse(gap.isContinuouslyActive(from, through))
        assertTrue(adjacent.isContinuouslyActive(from, through))
    }

    @Test
    fun `an overnight window can overlap or meet the next window across the week boundary`() {
        val sunday = TimeWindow(22 * 60, 120)
        val from = monday.minusHours(1)
        val through = monday.plusHours(3)
        for (start in listOf(60, 120)) {
            val schedule = WeeklySchedule(mapOf(7 to sunday, 1 to TimeWindow(start, 240)))
            assertTrue(schedule.isContinuouslyActive(from, through))
        }

        val gap = WeeklySchedule(mapOf(7 to sunday, 1 to TimeWindow(121, 240)))
        assertFalse(gap.isContinuouslyActive(from, through))
        assertFalse(gap.isContinuouslyActive(monday.plusMinutes(30), through))
    }

    @Test
    fun `a repeated week must have no intervening gaps`() {
        val from = monday.plusHours(12)
        val partial = WeeklySchedule(allWeek.days + (1 to TimeWindow(0, 1439)))
        assertFalse(partial.isContinuouslyActive(from, from.plusWeeks(1)))
        assertTrue(allWeek.isContinuouslyActive(from, from.plusYears(100)))
        assertFalse(partial.isContinuouslyActive(from, from.plusYears(100)))
    }

    @Test
    fun `clock rollback and zone changes cannot establish continuity`() {
        assertFalse(allWeek.isContinuouslyActive(monday, monday.minusNanos(1)))
        assertFalse(allWeek.isContinuouslyActive(monday, monday.withZoneSameInstant(ZoneId.of("Asia/Tokyo"))))
    }

    @Test
    fun `a repeated hour can hide a gap between two active local times`() {
        val first = ZonedDateTime.parse("2026-11-01T01:45:00-04:00[America/New_York]")
        val second = first.withLaterOffsetAtOverlap()
        val partial = WeeklySchedule(mapOf(7 to TimeWindow(90, 180)))

        assertTrue(partial.isActiveAt(first) && partial.isActiveAt(second))
        assertFalse(partial.isContinuouslyActive(first, second))
        assertTrue(allWeek.isContinuouslyActive(first, second))
    }
}
