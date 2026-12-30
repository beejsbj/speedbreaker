package dev.burooj.speedbreaker.presentation

import dev.burooj.speedbreaker.model.Settings
import dev.burooj.speedbreaker.model.isActiveAt
import dev.burooj.speedbreaker.model.nextStartAfter
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Home shows this only once the service is ready and at least one app has been chosen. */
internal sealed class HomeSchedule(
    val pillText: String,
    val description: String,
    val firstBreath: String,
) {
    class Active(count: Int, appLabel: String?) : HomeSchedule(
        pillText = "Active · ${appsPhrase(count)}",
        description = "Speedbreaker is active on ${appsPhrase(count)}",
        firstBreath = "Open ${appLabel ?: "a chosen app"} and your first one begins.",
    )

    class Resting(until: String, starts: String, appLabel: String) : HomeSchedule(
        pillText = "Resting until $until",
        description = "Speedbreaker is on, resting until $until",
        firstBreath = "$appLabel’s active hours start $starts. Open it then for your first breath.",
    )

    class NoActiveDays(settings: Settings) : HomeSchedule(
        pillText = "No active days",
        description = "No active days",
        firstBreath = when {
            settings.apps.values.any { it.schedule == null } ->
                "Choose at least one day in Schedule for breaths to begin."
            settings.schedule?.days?.isEmpty() == true ->
                "In a chosen app’s Schedule, add a day for breaths to begin."
            else -> "In a chosen app’s Schedule, add a day or select Default."
        },
    )
}

private fun appsPhrase(count: Int): String = if (count == 1) "1 app" else "$count apps"

/** An app's own hours replace the default, even when its week is empty. */
internal fun homeSchedule(
    settings: Settings,
    nowEpochMs: Long,
    zone: ZoneId,
    use24Hour: Boolean,
    label: (String) -> String,
): HomeSchedule {
    val now = Instant.ofEpochMilli(nowEpochMs).atZone(zone)
    val schedules = settings.apps.mapValues { (_, policy) -> policy.schedule ?: settings.schedule }
    val active = schedules.filterValues { it.isActiveAt(now) }.keys
    if (active.isNotEmpty()) {
        // "A chosen app" is safe only if all of them are active. Otherwise name one that is.
        val example = if (active.size == 1 || active.size < schedules.size) label(active.first()) else null
        return HomeSchedule.Active(active.size, example)
    }

    val (app, next) = schedules.mapNotNull { (app, schedule) ->
        schedule.nextStartAfter(now)?.let { app to it }
    }.minByOrNull { it.second.toInstant() } ?: return HomeSchedule.NoActiveDays(settings)
    val clock = formatMinute(next.hour * 60 + next.minute, use24Hour)
    val time = when {
        next.withLaterOffsetAtOverlap() != next -> "$clock before the clocks go back"
        next.withEarlierOffsetAtOverlap() != next && now.offset != next.offset -> "$clock after the clocks go back"
        else -> clock
    }
    val today = now.toLocalDate()
    val day = when {
        next.toLocalDate() == today -> ""
        // A clock jump can skip this week's entire window.
        next.toLocalDate() >= today.plusWeeks(1) -> next.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())) + " "
        else -> "${WEEKDAY_NAMES[next.dayOfWeek.value - 1]} "
    }
    return HomeSchedule.Resting(until = "$day$time", starts = "${day}at $time", appLabel = label(app))
}

/**
 * Blocked notifications only stop Pause, so they are a quiet line under the figures and not a
 * fault. While resting there is no breath to pause, so the line waits.
 */
internal fun pauseNote(schedule: HomeSchedule, notificationsAllowed: Boolean): String? =
    if (schedule is HomeSchedule.Active && !notificationsAllowed) {
        "Pause 15 min needs notifications. Allow them in Settings."
    } else {
        null
    }

/** Which of the two first-time steps are done; [current] is the one to do next. */
internal data class SetupProgress(val accessibility: Boolean, val apps: Boolean) {
    val remaining: Int get() = listOf(accessibility, apps).count { !it }
    val current: Int get() = if (!accessibility) 1 else 2
}

/**
 * Setup progress while the breathing total is empty and a step is still open; null otherwise.
 * Once a breath has been counted the same states are repairs and keep their own words. Resetting
 * the total empties it again, so a repair soon after a reset reads as setup; the steps are the
 * same either way.
 */
internal fun setupProgress(
    protection: Protection,
    hasApps: Boolean,
    hasBreathed: Boolean,
): SetupProgress? = when {
    hasBreathed -> null
    protection == Protection.Off -> SetupProgress(accessibility = false, apps = hasApps)
    protection == Protection.On && !hasApps -> SetupProgress(accessibility = true, apps = false)
    else -> null
}

internal fun setupTitle(progress: SetupProgress): String =
    if (progress.remaining == 1) "One step left" else "Two steps to start"

/**
 * Whether Android will no longer show a permission's prompt, so only app info can change it.
 * Android stops after two refusals. Three signs, any of which is enough once a request comes back
 * refused with no further ask allowed:
 * - it could ask before this request and cannot now, so this was the final refusal;
 * - the answer came back at once, so no prompt was shown;
 * - the same thing happened on the request before ([earlierSilentRefusals]), which covers a slow
 *   phone where "at once" takes longer than the threshold.
 * A prompt someone read and dismissed shows none of them the first time, and is asked again.
 */
internal fun promptWasWithheld(
    granted: Boolean,
    couldAskBefore: Boolean,
    mayAskAgain: Boolean,
    answeredAfterMs: Long,
    earlierSilentRefusals: Int,
): Boolean = !granted && !mayAskAgain &&
    (couldAskBefore || answeredAfterMs in 0 until PROMPT_SHOWN_AFTER_MS || earlierSilentRefusals >= 1)

private const val PROMPT_SHOWN_AFTER_MS = 500L
