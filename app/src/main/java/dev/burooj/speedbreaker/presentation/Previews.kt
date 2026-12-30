package dev.burooj.speedbreaker.presentation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.burooj.speedbreaker.presentation.components.Section
import dev.burooj.speedbreaker.presentation.components.Tile
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.tooling.preview.Preview
import dev.burooj.speedbreaker.enforcement.Breaker
import dev.burooj.speedbreaker.enforcement.Trigger
import dev.burooj.speedbreaker.model.AppPolicy
import dev.burooj.speedbreaker.model.BreathChoices
import dev.burooj.speedbreaker.model.BreathStats
import dev.burooj.speedbreaker.model.Settings
import dev.burooj.speedbreaker.model.TimeWindow
import dev.burooj.speedbreaker.model.WeeklySchedule
import dev.burooj.speedbreaker.presentation.components.AppCatalog
import dev.burooj.speedbreaker.presentation.components.LocalAppCatalog
import dev.burooj.speedbreaker.presentation.theme.SpeedbreakerTheme

/*
 * Every screen in every state that matters, with fixed data. The screenshot
 * tests render this same gallery, so a preview here is also a reviewable PNG.
 */

internal data class GallerySpec(
    val name: String,
    val landscape: Boolean = false,
    val fontScale: Float = 1f,
    val heightDp: Int = 915,
    val dark: Boolean = false,
    val content: @Composable () -> Unit,
)

internal val Gallery: List<GallerySpec> = listOf(
    GallerySpec("overlay-01-breath") { OverlaySample(elapsedMs = 3_000) },
    GallerySpec("overlay-02-choices-waiting") { OverlaySample(elapsedMs = 11_000, breathSeconds = 20) },
    GallerySpec("overlay-03-choices-ready") { OverlaySample(elapsedMs = 21_000, breathSeconds = 20) },
    GallerySpec("overlay-04-checkin-no-redirects-no-pauses") {
        OverlaySample(
            elapsedMs = 14_000,
            trigger = Trigger.CONTINUOUS,
            redirects = emptyList(),
            pauseTokensLeft = 0,
        )
    },
    GallerySpec("overlay-06-landscape", landscape = true) { OverlaySample(elapsedMs = 11_000, breathSeconds = 20) },
    GallerySpec("overlay-07-large-text", fontScale = 1.6f) { OverlaySample(elapsedMs = 14_000) },
    GallerySpec("overlay-08-reduced-motion-breath") { OverlaySample(elapsedMs = 3_000, motionEnabled = false) },
    GallerySpec("setup-00-loading") { Screen { LoadingScreen() } },
    GallerySpec("setup-01-welcome") { Screen { WelcomeScreen(onAccept = {}) } },
    GallerySpec("setup-05-disclosure") {
        Screen { WelcomeScreen(startOnDisclosure = true, onAccept = {}) }
    },
    GallerySpec("setup-02-home-off") { Screen { HomeSample(Protection.Off, FreshInstall, notifications = false) } },
    GallerySpec("setup-03-home-ready-no-apps") {
        Screen { HomeSample(Protection.On, FreshInstall, notifications = false) }
    },
    GallerySpec("setup-04-app-picker") {
        Screen {
            AppPickerScreen(
                apps = SampleApps,
                selected = setOf(INSTAGRAM, YOUTUBE),
                onBack = {},
                onSetSelected = { _, _ -> },
            )
        }
    },
    GallerySpec("settings-01-home-on") { Screen { HomeSample(Protection.On, SampleSettings, withBreaths = true) } },
    GallerySpec("settings-02-home-needs-attention") {
        Screen { HomeSample(Protection.Broken, SampleSettings, withBreaths = true) }
    },
    GallerySpec("settings-15-home-off-after-use") {
        Screen { HomeSample(Protection.Off, SampleSettings, withBreaths = true) }
    },
    GallerySpec("settings-20-settings-always-on", heightDp = 1700) {
        Screen { SettingsSample(settings = SampleSettings.copy(schedule = null, redirects = emptyList())) }
    },
    GallerySpec("settings-04-app") {
        Screen {
            AppSettingsScreen(
                packageName = YOUTUBE,
                settings = SampleSettings,
                onBack = {},
                onPolicyTransform = {},
                onRedirects = {},
                onRemove = {},
            )
        }
    },
    GallerySpec("settings-05-redirect-picker") {
        Screen {
            RedirectPickerScreen(
                title = "Detours",
                apps = SampleApps.filter { it.packageName !in SampleSettings.apps },
                initial = listOf(KINDLE, NOTES, DUOLINGO),
                onBack = {},
                onSave = {},
            )
        }
    },
    GallerySpec("settings-16-help", heightDp = 1500) {
        Screen { HelpScreen(onBack = {}, onGuide = {}, onPrivacy = {}, versionName = "1.0.5") }
    },
    GallerySpec("settings-17-help-large-text", fontScale = 1.6f, heightDp = 1500) {
        Screen { HelpScreen(onBack = {}, onGuide = {}, onPrivacy = {}, versionName = "1.0.5") }
    },
    GallerySpec("settings-08-schedule-hours") {
        Screen {
            Column(Modifier.safeDrawingPadding().padding(20.dp)) {
                Section(title = "Schedule") { Tile { WeekEditor(SplitWeek, onTransform = {}) } }
            }
        }
    },
    GallerySpec("settings-09-time-picker") { Screen { TimePickerSample(typing = false) } },
    GallerySpec("settings-10-time-typed") { Screen { TimePickerSample(typing = true) } },
    GallerySpec("settings-07-home-large-text", fontScale = 1.6f) {
        Screen { HomeSample(Protection.On, SampleSettings, withBreaths = true) }
    },
    GallerySpec("settings-11-home-first-breath") {
        Screen { HomeSample(Protection.On, OnlyInstagram) }
    },
    GallerySpec("settings-12-home-notifications-blocked") {
        Screen { HomeSample(Protection.On, SampleSettings, notifications = false, withBreaths = true) }
    },
    GallerySpec("settings-14-settings", heightDp = 2100) { Screen { SettingsSample() } },
    GallerySpec("settings-18-settings-phone-optional", heightDp = 2100) {
        Screen { SettingsSample(phoneAllowed = false) }
    },
    GallerySpec("settings-19-settings-phone-app-info", heightDp = 2100) {
        Screen { SettingsSample(phoneAllowed = false, phoneNeedsSettings = true) }
    },
    GallerySpec("settings-21-settings-large-text", fontScale = 1.6f, heightDp = 3400) { Screen { SettingsSample() } },
    GallerySpec("settings-13-home-resting") {
        Screen { HomeSample(Protection.On, OnlyInstagram, withBreaths = true, now = RestingNow) }
    },
    GallerySpec("settings-22-home-choices-not-counted-yet") {
        Screen { HomeSample(Protection.On, SampleSettings, withBreaths = true, withChoices = false) }
    },
    GallerySpec("settings-23-home-no-active-days", fontScale = 1.6f) {
        Screen { HomeSample(Protection.On, OnlyInstagram.copy(schedule = WeeklySchedule())) }
    },
    GallerySpec("settings-24-home-first-breath-resting", landscape = true) {
        Screen { HomeSample(Protection.On, OnlyInstagram, now = RestingNow) }
    },
    GallerySpec("stats-01-your-breaths", heightDp = 1500) { Screen { StatsSample() } },
    GallerySpec("stats-02-your-breaths-not-counted-yet", heightDp = 1500) {
        Screen { StatsSample(choices = BreathChoices()) }
    },
    GallerySpec("stats-03-your-breaths-large-text", fontScale = 1.6f, heightDp = 2400) { Screen { StatsSample() } },
    GallerySpec("stats-04-your-breaths-no-detours", heightDp = 1500) {
        Screen { StatsSample(settings = OnlyInstagram.copy(redirects = emptyList()), choices = SampleChoices.copy(detours = emptyMap())) }
    },
)

/* ---------- Samples ---------- */

/**
 * The gallery's fixed clocks. Home reads the schedule at "now", so a real clock would make the
 * screenshots depend on when CI ran. Wednesday 10:30 is inside the sample weekday hours;
 * Monday 06:30 is before them.
 */
private val ActiveNow: Long = localEpochMs(2026, 10, 14, 10, 30)
private val RestingNow: Long = localEpochMs(2026, 10, 19, 6, 30)

private fun localEpochMs(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
    java.time.ZonedDateTime.of(year, month, day, hour, minute, 0, 0, java.time.ZoneId.systemDefault())
        .toInstant().toEpochMilli()

/** 18 minutes over 94 breaths, 2 of them on the day [now] falls in. */
private fun sampleStats(now: Long) = BreathStats(
    totalMs = 18 * 60_000L,
    totalBreaths = 94,
    todayKey = dev.burooj.speedbreaker.model.localDayKey(now, java.time.ZoneId.systemDefault()),
    todayMs = 2 * 60_000L,
)

/** 94 breaths' worth of endings, six chosen detours of which four were taken, and a week ending at [ActiveNow]. */
private val SampleChoices: BreathChoices = BreathChoices(
    since = "2026-10-01",
    left = 41,
    continued = 36,
    detoured = 12,
    timeOff = 3,
    other = 2,
    detours = mapOf(KINDLE to 6L, NOTES to 3L, DUOLINGO to 2L, MAPS to 1L),
    days = dev.burooj.speedbreaker.model.weekOf(
        dev.burooj.speedbreaker.model.localDayKey(ActiveNow, java.time.ZoneId.systemDefault()),
    ).zip(listOf(96_000L, 156_000L, 60_000L, 204_000L, 138_000L, 0L, 120_000L)).toMap(),
)

@Composable
private fun StatsSample(
    settings: Settings = SampleSettings,
    choices: BreathChoices = SampleChoices,
) = StatsScreen(
    stats = sampleStats(ActiveNow),
    choices = choices,
    settings = settings,
    today = dev.burooj.speedbreaker.model.localDayKey(ActiveNow, java.time.ZoneId.systemDefault()),
    onBack = {},
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerSample(typing: Boolean) {
    val state = rememberTimePickerState(initialHour = 18, initialMinute = 0, is24Hour = false)
    Column(Modifier.safeDrawingPadding().padding(20.dp)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(24.dp)) {
                Text("Until", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 16.dp))
                TimePickerPanel(state, typing = typing, clashes = false, isEnd = true)
            }
        }
    }
}

@Composable
private fun OverlaySample(
    elapsedMs: Long,
    breathSeconds: Int = 12,
    trigger: Trigger = Trigger.OPENING,
    redirects: List<RedirectDestination> = SampleRedirects,
    pauseTokensLeft: Int = 2,
    motionEnabled: Boolean = true,
) = WithCatalog {
    BreakerOverlay(
        breaker = Breaker(INSTAGRAM, trigger, startedElapsedMs = 0, breathSeconds = breathSeconds),
        targetLabel = "Instagram",
        nowElapsedMs = elapsedMs,
        pauseTokensLeft = pauseTokensLeft,
        pauseResetLabel = "resets tomorrow",
        pauseAvailable = true,
        redirects = redirects,
        motionEnabled = motionEnabled,
        onChoice = {},
    )
}

@Composable
private fun HomeSample(
    protection: Protection,
    settings: Settings,
    notifications: Boolean = true,
    withBreaths: Boolean = false,
    now: Long = ActiveNow,
    withChoices: Boolean = withBreaths,
) = HomeScreen(
    settings = settings,
    protection = protection,
    runtimeError = null,
    notificationsAllowed = notifications,
    onEnableAccessibility = {},
    onOpenAppInfo = {},
    onChooseApps = {},
    onSettings = {},
    onApp = {},
    nowEpochMs = now,
    stats = if (withBreaths) sampleStats(now) else BreathStats(),
    choices = if (withChoices) SampleChoices else BreathChoices(),
)

@Composable
private fun SettingsSample(
    phoneNeedsSettings: Boolean = false,
    phoneAllowed: Boolean = true,
    settings: Settings = SampleSettings,
) = SettingsScreen(
    settings = settings,
    notificationsAllowed = true,
    onBack = {},
    onBreathChange = {},
    onScheduleTransform = {},
    onDetours = {},
    onNotifications = {},
    onOpenAppInfo = {},
    onHelp = {},
    onPrivacy = {},
    phoneNeedsSettings = phoneNeedsSettings,
    phoneAllowed = phoneAllowed,
    canResetStats = true,
    versionName = "1.0.6",
)

@Composable
private fun Screen(content: @Composable () -> Unit) = WithCatalog {
    SpeedbreakerTheme {
        Surface(color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
            content()
        }
    }
}

@Composable
private fun WithCatalog(content: @Composable () -> Unit) = CompositionLocalProvider(
    LocalAppCatalog provides PreviewCatalog,
    LocalStillBreath provides true,
    content = content,
)

private object PreviewCatalog : AppCatalog {
    override fun label(packageName: String): String =
        SampleApps.firstOrNull { it.packageName == packageName }?.label ?: packageName

    override fun icon(packageName: String): ImageBitmap? = null
}

private const val INSTAGRAM = "com.instagram.android"
private const val YOUTUBE = "com.google.android.youtube"
private const val REDDIT = "com.reddit.frontpage"
private const val KINDLE = "com.amazon.kindle"
private const val NOTES = "com.samsung.android.app.notes"
private const val DUOLINGO = "com.duolingo"
private const val MAPS = "com.google.android.apps.maps"
private const val SPOTIFY = "com.spotify.music"
private const val SIGNAL = "org.thoughtcrime.securesms"

private val SampleApps = listOf(
    LaunchableApp("com.android.chrome", "Chrome"),
    LaunchableApp(DUOLINGO, "Duolingo"),
    LaunchableApp("com.google.android.gm", "Gmail"),
    LaunchableApp(INSTAGRAM, "Instagram"),
    LaunchableApp(KINDLE, "Kindle"),
    LaunchableApp(MAPS, "Maps"),
    LaunchableApp(NOTES, "Notes"),
    LaunchableApp(REDDIT, "Reddit"),
    LaunchableApp(SPOTIFY, "Spotify"),
    LaunchableApp(SIGNAL, "Signal"),
    LaunchableApp(YOUTUBE, "YouTube"),
)

private val SampleRedirects = listOf(
    RedirectDestination(KINDLE, "Kindle"),
    RedirectDestination(NOTES, "Notes"),
    RedirectDestination(DUOLINGO, "Duolingo"),
    RedirectDestination(MAPS, "Maps"),
)

private val SplitWeek = WeeklySchedule(
    (1..5).associateWith { TimeWindow(9 * 60, 17 * 60) } + (6 to TimeWindow(10 * 60, 1440)) + (7 to TimeWindow(10 * 60, 1440)),
)

private val Weekdays9to5 = WeeklySchedule((1..5).associateWith { TimeWindow(9 * 60, 17 * 60) })

/** What Home has to work with straight after consent: nothing chosen, nothing changed. */
private val FreshInstall = Settings(consentAccepted = true)

private val OnlyInstagram = Settings(
    consentAccepted = true,
    apps = mapOf(INSTAGRAM to AppPolicy()),
    redirects = listOf(KINDLE, NOTES, DUOLINGO, MAPS),
    schedule = Weekdays9to5,
)

private val SampleSettings = Settings(
    consentAccepted = true,
    breathSeconds = 12,
    apps = mapOf(
        INSTAGRAM to AppPolicy(),
        YOUTUBE to AppPolicy(
            continuousSeconds = 20 * 60,
            schedule = WeeklySchedule(
                (1..5).associateWith { TimeWindow(18 * 60, 1 * 60) } + (6 to TimeWindow(10 * 60, 1440)),
            ),
        ),
        REDDIT to AppPolicy(continuousSeconds = null, redirects = listOf(SPOTIFY, SIGNAL)),
    ),
    redirects = listOf(KINDLE, NOTES, DUOLINGO, MAPS),
    schedule = Weekdays9to5,
)

/* ---------- Android Studio previews ---------- */

@Composable
private fun gallery(name: String) = Gallery.first { it.name == name }.content()

@Preview(name = "Overlay · breath", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PreviewOverlayBreath() = gallery("overlay-01-breath")

@Preview(name = "Overlay · choices", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PreviewOverlayChoices() = gallery("overlay-02-choices-waiting")

@Preview(name = "Overlay · landscape", widthDp = 915, heightDp = 412, showBackground = true)
@Composable
private fun PreviewOverlayLandscape() = gallery("overlay-06-landscape")

@Preview(name = "Overlay · large text", widthDp = 412, heightDp = 915, fontScale = 1.6f, showBackground = true)
@Composable
private fun PreviewOverlayLargeText() = gallery("overlay-07-large-text")

@Preview(name = "Welcome", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PreviewWelcome() = gallery("setup-01-welcome")

@Preview(name = "Home · on", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PreviewHomeOn() = gallery("settings-01-home-on")

@Preview(name = "Home · off", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PreviewHomeOff() = gallery("setup-02-home-off")

@Preview(name = "Your breaths", widthDp = 412, heightDp = 1500, showBackground = true)
@Composable
private fun PreviewStats() = gallery("stats-01-your-breaths")

@Preview(name = "Settings", widthDp = 412, heightDp = 2100, showBackground = true)
@Composable
private fun PreviewSettings() = gallery("settings-14-settings")

@Preview(name = "App", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PreviewApp() = gallery("settings-04-app")

@Preview(name = "Redirect picker", widthDp = 412, heightDp = 915, showBackground = true)
@Composable
private fun PreviewRedirectPicker() = gallery("settings-05-redirect-picker")
