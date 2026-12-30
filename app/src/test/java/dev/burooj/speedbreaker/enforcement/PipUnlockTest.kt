package dev.burooj.speedbreaker.enforcement

import dev.burooj.speedbreaker.model.AppPolicy
import dev.burooj.speedbreaker.model.Settings
import dev.burooj.speedbreaker.model.TimeWindow
import dev.burooj.speedbreaker.model.WeeklySchedule
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PipUnlockTest {
    private val settings = Settings(
        consentAccepted = true,
        apps = mapOf(TARGET to AppPolicy(continuousSeconds = 10)),
    )

    @Test
    fun `repeated passive unlocks preserve active time and count no time behind keyguard`() {
        val engine = passivelyResumed()
        assertNull(engine.tick(pip(16_000)))
        assertNull(engine.tick(locked(17_000)))
        assertNull(engine.tick(locked(60_000, interactive = true)))
        assertNull(engine.tick(pip(61_000)))

        // One second before each lock, then eight more seconds in view.
        assertNull(engine.tick(pip(68_999)))
        assertEquals(Trigger.CONTINUOUS, engine.tick(pip(69_000)))
    }

    @Test
    fun `PiP identity comes from the last unlocked frame even when lock hides all roots`() {
        val engine = continuedInPip()
        val hidden = locked(14_000, interactive = true).copy(visiblePackages = emptySet(), pipOnly = emptyMap())
        assertNull(engine.tick(hidden))
        assertNull(engine.tick(pip(15_000)))
    }

    @Test
    fun `expansion split screen and a different PiP window open even after passive resumption`() {
        // A mixed PiP and ordinary window for the same package also has no PiP-only entry.
        for (next in listOf(full(15_250), split(15_250), pip(15_250, id = 43))) {
            val direct = continuedInPip()
            assertNull(direct.tick(locked(14_000)))
            assertEquals("On unlock $next", Trigger.OPENING, direct.tick(next))
            assertEquals("After unlock $next", Trigger.OPENING, passivelyResumed().tick(next))
        }
    }

    @Test
    fun `ordinary expansion stays in session but a stale PiP sighting cannot survive lock`() {
        for (beforeLock in listOf(full(13_500), split(13_500), away(13_500))) {
            val engine = continuedInPip()
            assertNull(engine.tick(beforeLock))
            assertNull(engine.tick(locked(14_000)))
            assertEquals("Before lock $beforeLock", Trigger.OPENING, engine.tick(pip(15_000)))
        }
    }

    @Test
    fun `a fresh PiP still opens and locking during its opening cannot bypass Continue`() {
        val engine = EnforcementEngine()
        assertNull(engine.tick(locked(0)))
        assertEquals(Trigger.OPENING, engine.tick(pip(1_000)))
        assertNull(engine.tick(locked(2_000)))
        assertEquals(Trigger.OPENING, engine.tick(pip(3_000)))
    }

    @Test
    fun `locking during a continuous breath does not grant a passive return`() {
        val engine = continuedInPip()
        assertEquals(Trigger.CONTINUOUS, engine.tick(pip(22_000)))
        assertNull(engine.tick(locked(23_000)))
        assertEquals(Trigger.OPENING, engine.tick(pip(24_000)))
    }

    @Test
    fun `other safety conditions during lock invalidate a passive return even with the screen off`() {
        for (interactive in listOf(false, true)) {
            val engine = continuedInPip()
            assertNull(engine.tick(locked(14_000)))
            assertNull(engine.tick(locked(14_250, interactive).copy(lockOnly = false)))
            assertNull(engine.tick(locked(14_500, interactive = true)))
            assertEquals(Trigger.OPENING, engine.tick(pip(15_000)))
        }
    }

    @Test
    fun `ordinary absence after a passive return keeps the exact ten second grace`() {
        val brief = passivelyResumed()
        assertNull(brief.tick(away(16_000)))
        assertNull(brief.tick(pip(26_000)))

        val longer = passivelyResumed()
        assertNull(longer.tick(away(16_000)))
        assertEquals(Trigger.OPENING, longer.tick(pip(26_001)))
    }

    @Test
    fun `a passive PiP does not exempt another selected app on unlock`() {
        val engine = continuedInPip()
        assertNull(engine.tick(locked(14_000)))
        val both = settings.copy(apps = settings.apps + (OTHER to AppPolicy()))
        val update = engine.update(both, pip(15_000))
        assertEquals(OTHER, update.breaker?.packageName)
        assertEquals(Trigger.OPENING, update.breaker?.trigger)
    }

    @Test
    fun `losing eligibility while locked always ends the session`() {
        for (inactive in listOf(
            settings.copy(consentAccepted = false),
            settings.copy(apps = emptyMap()),
            settings.copy(schedule = WeeklySchedule()),
        )) {
            val engine = continuedInPip()
            assertNull(engine.update(inactive, locked(14_000)).breaker)
            assertEquals(Trigger.OPENING, engine.tick(pip(15_000)))
        }
    }

    @Test
    fun `an empty wake cannot grant passive return to a later opening`() {
        val engine = continuedInPip()
        assertNull(engine.tick(locked(14_000)))
        assertNull(engine.tick(away(15_000).copy(visiblePackages = emptySet())))
        assertEquals(Trigger.OPENING, engine.tick(pip(16_000)))
    }

    @Test
    fun `held windows keep ordinary grace but cannot prove the last frame before a lock`() {
        for (engine in listOf(continuedInPip(), passivelyResumed())) {
            assertNull(engine.tick(pip(15_250).copy(windowsCached = true)))
            assertNull(engine.tick(locked(16_000)))
            assertEquals(Trigger.OPENING, engine.tick(pip(17_000)))
        }
        val engine = continuedInPip()
        assertNull(engine.tick(locked(14_000)))
        assertEquals(Trigger.OPENING, engine.tick(pip(15_000).copy(windowsCached = true)))
    }

    @Test
    fun `sleeping through an inactive minute ends the session even without a ticker callback`() {
        val start = Instant.parse("2026-12-28T23:59:30Z").toEpochMilli()
        for (firstMinute in listOf(0, 1)) {
            val schedule = WeeklySchedule((1..7).associateWith { TimeWindow(firstMinute, 1440) })
            val scheduled = settings.copy(schedule = schedule)
            val engine = EnforcementEngine()
            fun at(ms: Long) = pip(ms).copy(epochMs = start + ms)
            engine.update(scheduled, at(0))
            engine.choose(Choice.Continue, scheduled, at(12_000))
            assertNull(engine.update(scheduled, at(19_000)).breaker)
            assertNull(engine.update(scheduled, locked(20_000).copy(epochMs = start + 20_000)).breaker)
            val wake = engine.update(scheduled, at(100_000))
            if (firstMinute == 0) assertNull(wake.breaker)
            else assertEquals(Trigger.OPENING, wake.breaker?.trigger)
        }
    }

    private fun continuedInPip() = EnforcementEngine().also { engine ->
        assertEquals(Trigger.OPENING, engine.tick(full(0)))
        assertNull(engine.choose(Choice.Continue, settings, full(12_000)).breaker)
        assertNull(engine.tick(pip(13_000)))
    }

    private fun passivelyResumed() = continuedInPip().also { engine ->
        assertNull(engine.tick(locked(14_000)))
        assertNull(engine.tick(locked(14_500, interactive = true)))
        assertNull(engine.tick(pip(15_000)))
    }

    private fun EnforcementEngine.tick(observation: Observation) =
        update(settings, observation).breaker?.trigger

    private fun full(ms: Long) = Observation(
        visiblePackages = setOf(TARGET),
        interactive = true,
        safetyUiVisible = false,
        elapsedMs = ms,
        epochMs = 1_781_000_000_000L + ms,
        zoneId = ZoneOffset.UTC,
    )

    private fun away(ms: Long) = full(ms).copy(visiblePackages = setOf(OTHER))
    private fun split(ms: Long) = full(ms).copy(visiblePackages = setOf(TARGET, OTHER))
    private fun pip(ms: Long, id: Int = 42) = split(ms).copy(pipOnly = mapOf(TARGET to id))
    private fun locked(ms: Long, interactive: Boolean = false) = pip(ms).copy(
        interactive = interactive,
        safetyUiVisible = true,
        lockOnly = true,
    )

    private companion object {
        const val TARGET = "a.target"
        const val OTHER = "z.other"
    }
}
