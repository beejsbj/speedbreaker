package dev.burooj.speedbreaker.presentation

import dev.burooj.speedbreaker.model.AppPolicy
import dev.burooj.speedbreaker.model.Settings
import dev.burooj.speedbreaker.model.TimeWindow
import dev.burooj.speedbreaker.model.WeeklySchedule
import dev.burooj.speedbreaker.model.nextStartAfter
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import java.util.Locale
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class HomeStatusTest {
    private val originalLocale = Locale.getDefault()

    @Before
    fun useEnglishClock() = Locale.setDefault(Locale.US)

    @After
    fun restoreLocale() = Locale.setDefault(originalLocale)

    private val zone = ZoneId.of("America/Toronto")
    private val weekdays9to5 = WeeklySchedule((1..5).associateWith { TimeWindow(9 * 60, 17 * 60) })

    // 2026-10-19 is a Monday.
    private fun at(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 10, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun settings(vararg policies: AppPolicy, schedule: WeeklySchedule? = weekdays9to5) =
        Settings(apps = policies.mapIndexed { i, p -> "app.$i" to p }.toMap(), schedule = schedule)

    private fun status(settings: Settings, now: Long, use24Hour: Boolean = false) =
        homeSchedule(settings, now, zone, use24Hour) { it }

    @Test
    fun restsUntilTodaysStartBeforeHours() {
        val resting = status(settings(AppPolicy()), at(19, 6, 30))
        assertEquals("Resting until 9 AM", resting.pillText)
        assertEquals("Speedbreaker is on, resting until 9 AM", resting.description)
        assertEquals("app.0’s active hours start at 9 AM. Open it then for your first breath.", resting.firstBreath)
    }

    @Test
    fun restsUntilNamedDayAfterHoursEnd() {
        val afterHours = status(settings(AppPolicy()), at(19, 17))
        assertEquals("Resting until Tue 9 AM", afterHours.pillText)
        assertEquals("app.0’s active hours start Tue at 9 AM. Open it then for your first breath.", afterHours.firstBreath)
        assertEquals("Resting until Mon 9 AM", status(settings(AppPolicy()), at(23, 18)).pillText)
    }

    @Test
    fun usesTheUsersClockFormat() {
        assertEquals("Resting until 09:00", status(settings(AppPolicy()), at(19, 6), use24Hour = true).pillText)
    }

    @Test
    fun onlyAppsInsideTheirHoursCountAndTheInvitationNamesOneThatIsActive() {
        val empty = AppPolicy(schedule = WeeklySchedule())
        val always = AppPolicy(schedule = allDaySchedule())
        val mixed = settings(empty, AppPolicy(), always)
        val early = status(mixed, at(19, 6))
        assertEquals("Active · 1 app", early.pillText)
        assertEquals("Speedbreaker is active on 1 app", early.description)
        assertEquals("Open app.2 and your first one begins.", early.firstBreath)
        val atStart = status(mixed, at(19, 9))
        assertEquals("Active · 2 apps", atStart.pillText)
        assertEquals("Open app.1 and your first one begins.", atStart.firstBreath)
    }

    @Test
    fun allAppsActiveWithoutASchedule() {
        val active = status(settings(AppPolicy(), AppPolicy(), AppPolicy(), schedule = null), at(19, 6))
        assertEquals("Active · 3 apps", active.pillText)
        assertEquals("Speedbreaker is active on 3 apps", active.description)
        assertEquals("Open a chosen app and your first one begins.", active.firstBreath)
    }

    @Test
    fun picksTheSoonestStartAcrossAppsAndIgnoresEmptyOverrides() {
        val empty = AppPolicy(schedule = WeeklySchedule())
        val evenings = AppPolicy(schedule = WeeklySchedule((1..7).associateWith { TimeWindow(19 * 60, 22 * 60) }))
        val mixed = settings(empty, AppPolicy(), evenings)
        assertEquals("Resting until 9 AM", status(mixed, at(19, 6)).pillText)
        val next = status(mixed, at(19, 17, 30))
        assertEquals("Resting until 7 PM", next.pillText)
        assertEquals("app.2’s active hours start at 7 PM. Open it then for your first breath.", next.firstBreath)
    }

    @Test
    fun anOvernightWindowStillCountsAsActiveAfterMidnight() {
        val overnight = AppPolicy(schedule = WeeklySchedule(mapOf(1 to TimeWindow(22 * 60, 6 * 60))))
        // Tuesday 01:00 is inside Monday's 22:00-06:00 window.
        assertEquals("Active · 1 app", status(settings(overnight), at(20, 1)).pillText)
        assertEquals("Resting until Mon 10 PM", status(settings(overnight), at(20, 7)).pillText)
    }

    @Test
    fun aStartInTheSpringGapUsesTheFirstActiveInstant() {
        // Toronto jumps from 01:59 to 03:00 on Sunday, March 8.
        val before = LocalDateTime.of(2026, 3, 8, 1, 59).atZone(zone)
        val hours = WeeklySchedule(mapOf(7 to TimeWindow(150, 195))) // 02:30–03:15
        val target = settings(AppPolicy(), schedule = hours)
        val resting = status(target, before.toInstant().toEpochMilli(), use24Hour = true)
        assertEquals("Resting until 03:00", resting.pillText)
        assertEquals("app.0’s active hours start at 03:00. Open it then for your first breath.", resting.firstBreath)
        assertEquals("Active · 1 app", status(target, before.plusMinutes(1).toInstant().toEpochMilli()).pillText)
    }

    @Test
    fun aWindowSkippedEntirelyByTheSpringGapCanNextStartTwoWeeksOut() {
        val afterLastWindow = LocalDateTime.of(2026, 3, 1, 4, 0).atZone(zone)
        val hours = WeeklySchedule(mapOf(7 to TimeWindow(150, 180))) // 02:30–03:00, end exclusive
        val followingSunday = LocalDateTime.of(2026, 3, 15, 2, 30).atZone(zone)
        assertEquals(followingSunday, hours.nextStartAfter(afterLastWindow))
        val home = status(settings(AppPolicy(), schedule = hours), afterLastWindow.toInstant().toEpochMilli(), true)
        assertEquals("Resting until Sun 15 Mar 02:30", home.pillText)
        assertEquals("Speedbreaker is on, resting until Sun 15 Mar 02:30", home.description)
        assertEquals("app.0’s active hours start Sun 15 Mar at 02:30. Open it then for your first breath.", home.firstBreath)
    }

    @Test
    fun repeatedHourCanStillProvideTheEarliestStart() {
        val second = LocalDateTime.of(2026, 11, 1, 1, 15).atZone(zone).withLaterOffsetAtOverlap()
        val repeated = WeeklySchedule(mapOf(7 to TimeWindow(90, 120)))
        val later = WeeklySchedule(mapOf(7 to TimeWindow(150, 180)))
        val targets = settings(AppPolicy(schedule = later), AppPolicy(schedule = repeated))
        assertEquals(second.plusMinutes(15), repeated.nextStartAfter(second))
        val first = second.withEarlierOffsetAtOverlap()
        val upcoming = status(targets, first.toInstant().toEpochMilli(), use24Hour = true)
        assertEquals("Resting until 01:30 before the clocks go back", upcoming.pillText)
        val beforeRollback = first.plusMinutes(35)
        val short = WeeklySchedule(mapOf(7 to TimeWindow(90, 105)))
        val before = status(settings(AppPolicy(schedule = short)), beforeRollback.toInstant().toEpochMilli(), true)
        assertEquals("Resting until 01:30 after the clocks go back", before.pillText)
        assertEquals("Speedbreaker is on, resting until 01:30 after the clocks go back", before.description)
        assertEquals(
            "app.0’s active hours start at 01:30 after the clocks go back. Open it then for your first breath.",
            before.firstBreath,
        )
        val resting = status(targets, second.toInstant().toEpochMilli(), use24Hour = true)
        assertEquals("app.1’s active hours start at 01:30. Open it then for your first breath.", resting.firstBreath)
    }

    @Test
    fun rollingBackIntoAWindowReopensItAtTheTransition() {
        val before = LocalDateTime.of(2026, 11, 1, 1, 59).atZone(zone).withEarlierOffsetAtOverlap()
        val hours = WeeklySchedule(mapOf(7 to TimeWindow(30, 75)))
        assertEquals(before.plusMinutes(1), hours.nextStartAfter(before))
    }

    @Test
    fun emptyOverridesPointToTheAppsOwnSchedule() {
        val empty = AppPolicy(schedule = WeeklySchedule())
        val custom = status(settings(empty, empty), at(19, 10))
        assertEquals("No active days", custom.pillText)
        assertEquals("No active days", custom.description)
        assertEquals("In a chosen app’s Schedule, add a day or select Default.", custom.firstBreath)
        assertEquals(custom.firstBreath, status(settings(empty, schedule = null), at(19, 10)).firstBreath)

        // Selecting Default alone cannot help when the default is also empty.
        val bothEmpty = status(settings(empty, schedule = WeeklySchedule()), at(19, 10))
        assertEquals("In a chosen app’s Schedule, add a day for breaths to begin.", bothEmpty.firstBreath)
    }

    @Test
    fun aChosenAppThatInheritsAnEmptyWeekCanUseTheDefaultSchedule() {
        val mixed = settings(AppPolicy(schedule = WeeklySchedule()), AppPolicy(), schedule = WeeklySchedule())
        val inactive = status(mixed, at(19, 6))
        assertEquals("No active days", inactive.pillText)
        assertEquals("Choose at least one day in Schedule for breaths to begin.", inactive.firstBreath)
        assertNull(pauseNote(inactive, notificationsAllowed = false))
    }

    @Test
    fun blockedNotificationsAreAQuietLineAndWaitWhileResting() {
        val active = status(settings(AppPolicy()), at(19, 10))
        assertNull(pauseNote(active, notificationsAllowed = true))
        assertEquals(
            "Pause 15 min needs notifications. Allow them in Settings.",
            pauseNote(active, notificationsAllowed = false),
        )
        assertNull(pauseNote(status(settings(AppPolicy()), at(19, 6)), notificationsAllowed = false))
    }

    private fun setup(protection: Protection, hasApps: Boolean = false, hasBreathed: Boolean = false) =
        setupProgress(protection, hasApps, hasBreathed)

    @Test
    fun `setup counts down the steps a new person has left`() {
        val fresh = setup(Protection.Off)!!
        assertEquals(1, fresh.current)
        assertEquals("Two steps to start", setupTitle(fresh))

        val serviceOn = setup(Protection.On)!!
        assertEquals(2, serviceOn.current)
        assertEquals("One step left", setupTitle(serviceOn))
    }

    @Test
    fun `apps chosen before the service is on are already ticked`() {
        val appsFirst = setup(Protection.Off, hasApps = true)!!
        assertEquals(1, appsFirst.current)
        assertEquals("One step left", setupTitle(appsFirst))
    }

    @Test
    fun `setup ends when everything is done and gives way to repairs once a breath is counted`() {
        assertNull(setup(Protection.On, hasApps = true))
        assertNull(setup(Protection.Off, hasApps = true, hasBreathed = true))
        assertNull(setup(Protection.On, hasBreathed = true))
    }

    @Test
    fun `problems that are not setup steps keep their own words`() {
        assertNull(setup(Protection.Broken))
        assertNull(setup(Protection.CallUnavailable))
        assertNull(setup(Protection.CallActive))
    }

    private fun withheld(
        granted: Boolean = false,
        couldAskBefore: Boolean = false,
        mayAskAgain: Boolean = false,
        answeredAfterMs: Long = 3_000,
        earlierSilentRefusals: Int = 0,
    ) = promptWasWithheld(granted, couldAskBefore, mayAskAgain, answeredAfterMs, earlierSilentRefusals)

    @Test
    fun `the final refusal sends someone to app info at once`() {
        // Android could ask before this request and cannot now: that was the second "Don't allow".
        assertEquals(true, withheld(couldAskBefore = true))
    }

    @Test
    fun `a refusal Android made without asking sends someone to app info`() {
        assertEquals(true, withheld(answeredAfterMs = 40))
        assertEquals(true, withheld(answeredAfterMs = 499))
        // A slow phone can take longer than the threshold; the second such answer settles it.
        assertEquals(false, withheld(answeredAfterMs = 500))
        assertEquals(true, withheld(answeredAfterMs = 900, earlierSilentRefusals = 1))
    }

    @Test
    fun `a prompt that can still be shown is asked again`() {
        // Read and dismissed for the first time.
        assertEquals(false, withheld(answeredAfterMs = 3_000))
        // Refused once: Android will show it again.
        assertEquals(false, withheld(mayAskAgain = true, answeredAfterMs = 40))
        assertEquals(false, withheld(granted = true, couldAskBefore = true, answeredAfterMs = 40))
    }
}
