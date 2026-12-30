package dev.burooj.speedbreaker.presentation

import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.burooj.speedbreaker.R
import dev.burooj.speedbreaker.model.BreathChoices
import dev.burooj.speedbreaker.model.BreathStats
import dev.burooj.speedbreaker.model.PauseState
import dev.burooj.speedbreaker.model.Settings
import dev.burooj.speedbreaker.model.localDayKey
import dev.burooj.speedbreaker.presentation.components.AppGlyph
import dev.burooj.speedbreaker.presentation.components.BarAction
import dev.burooj.speedbreaker.presentation.components.ContentMaxWidth
import dev.burooj.speedbreaker.presentation.components.Eyebrow
import dev.burooj.speedbreaker.presentation.components.Glyphs
import dev.burooj.speedbreaker.presentation.components.MorphingLoader
import dev.burooj.speedbreaker.presentation.components.NavRow
import dev.burooj.speedbreaker.presentation.components.Page
import dev.burooj.speedbreaker.presentation.components.PrimaryAction
import dev.burooj.speedbreaker.presentation.components.QuietAction
import dev.burooj.speedbreaker.presentation.components.RowFrame
import dev.burooj.speedbreaker.presentation.components.RowIcon
import dev.burooj.speedbreaker.presentation.components.RowText
import dev.burooj.speedbreaker.presentation.components.Section
import dev.burooj.speedbreaker.presentation.components.StatusDot
import dev.burooj.speedbreaker.presentation.components.Tile
import dev.burooj.speedbreaker.presentation.components.appCatalog
import java.time.ZoneId
import kotlinx.coroutines.launch

/* ---------- First run ---------- */

/**
 * Two short pages before anything is switched on. The first says what Speedbreaker does; the
 * second is the Accessibility disclosure, which has to be read and accepted and so cannot be
 * skipped. Neither shows again once it is accepted.
 */
@Composable
internal fun WelcomeScreen(
    onDecline: () -> Unit = {},
    onPrivacy: () -> Unit = {},
    startOnDisclosure: Boolean = false,
    onAccept: () -> Unit,
) {
    var onDisclosure by rememberSaveable { mutableStateOf(startOnDisclosure) }
    // A fresh scroll position per page, so the disclosure always opens at its top.
    key(onDisclosure) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = ContentMaxWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 24.dp),
            ) {
                if (onDisclosure) {
                    BackHandler { onDisclosure = false }
                    DisclosurePage(onAccept, onDecline, onPrivacy)
                } else {
                    IntroPage(onContinue = { onDisclosure = true })
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.IntroPage(onContinue: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    BreathMark(Modifier.size(72.dp))
    Spacer(Modifier.height(32.dp))
    Text(
        text = "Make the next tap intentional.",
        style = MaterialTheme.typography.displaySmall,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(16.dp))
    Text(
        text = "Speedbreaker puts a short breath between you and the apps you choose.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(36.dp))
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        Promise(heading = "You choose the apps", body = "Pick the ones that pull at you. Nothing is chosen for you.")
        Promise(
            heading = "Opening one starts a breath",
            body = "Twelve seconds, unless you change it. For the first eight, there is only the breath.",
        )
        Promise(heading = "Then you decide", body = "Continue, leave, or go somewhere else.")
    }
    Spacer(Modifier.height(40.dp))
    PrimaryAction("Continue", onContinue, Modifier.fillMaxWidth())
}

@Composable
private fun ColumnScope.DisclosurePage(onAccept: () -> Unit, onDecline: () -> Unit, onPrivacy: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Text(
        text = "Before you turn it on",
        style = MaterialTheme.typography.displaySmall,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(12.dp))
    Text(
        text = "Speedbreaker uses Android’s Accessibility service. Here is what that means.",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(24.dp))
    Section(title = null) {
        DisclosureItem(
            icon = Glyphs.Breath,
            title = "It sees which app is open",
            body = "That’s how it knows when to start a breath. It doesn’t read what’s on the screen " +
                "or what you type, and nothing leaves your phone.",
        )
        DisclosureItem(
            icon = Glyphs.Clock,
            title = "The first eight seconds are held",
            body = "Back, Home, Recents and the notification shade won’t close a breath. Detected calls, " +
                "the lock screen and Android Settings end it at once. Without the optional Phone permission, " +
                "a call with no ringtone (silent, vibrate or Do Not Disturb) can stay hidden behind a breath.",
        )
        DisclosureItem(
            icon = Glyphs.Shield,
            title = "It keeps a few totals",
            body = "Your settings and running totals of your breaths stay on this phone and can be " +
                "reset. No analytics, no cloud.",
        )
    }
    Spacer(Modifier.height(24.dp))
    PrimaryAction("I understand — continue", onAccept, Modifier.fillMaxWidth())
    Spacer(Modifier.height(12.dp))
    QuietAction("Not now — close", onDecline, Modifier.fillMaxWidth())
    Spacer(Modifier.height(4.dp))
    // A link, not a third pill: the page has one way forward and one way out.
    TextButton(onClick = onPrivacy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
        Text(
            "Privacy policy",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** One disclosed fact as a settings-style tile: a glyph, a plain title, a sentence or two beneath. */
@Composable
private fun DisclosureItem(icon: ImageVector, title: String, body: String) {
    RowFrame(leading = { RowIcon(icon) }) {
        RowText(title = title, summary = body)
    }
}

@Composable
private fun Promise(heading: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Eyebrow(heading, Modifier.semantics { heading() })
        Text(body, style = MaterialTheme.typography.bodyLarge)
    }
}

/** A still version of the overlay's breath, used as the app's mark. */
@Composable
internal fun BreathMark(modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onBackground
    Canvas(modifier) {
        val outer = size.minDimension / 2f
        drawCircle(ink.copy(alpha = 0.05f), radius = outer)
        drawCircle(ink.copy(alpha = 0.10f), radius = outer * 0.68f)
        drawCircle(ink.copy(alpha = 0.6f), radius = outer * 0.68f, style = Stroke(width = 1.25.dp.toPx()))
        drawCircle(ink, radius = 2.5.dp.toPx())
    }
}

@Composable
internal fun LoadingScreen() {
    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            MorphingLoader(size = 56.dp, still = LocalStillBreath.current)
            Spacer(Modifier.height(24.dp))
            Text(
                "Opening your settings…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun StorageFailureScreen(error: String?) {
    Page(title = "Speedbreaker is off", onBack = null, eyebrow = "Speedbreaker") {
        Notice(
            tone = NoticeTone.Repair,
            text = error ?: "Local settings aren’t available, so Speedbreaker can’t start.",
        )
        Text(
            "Restart the app after resolving the storage problem.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/* ---------- Home ---------- */

internal enum class Protection {
    /** Accessibility is off: nothing is paused. */
    Off,

    /** Accessibility is on but the service is not connected or reported an error. */
    Broken,

    /** Connected and able to pause chosen apps. */
    On,

    CallUnavailable,
    CallActive,
}

/**
 * Home says what is happening: is it working, how much has been breathed, which apps. Whatever a
 * person sets or checks is behind the gear, on Settings. Setup is the same page — undone steps
 * simply lead. While breaths work and apps are chosen, the header is the status pill, the
 * breathing total and what followed the breaths; every other state keeps its serif title and
 * repair notice.
 */
@Composable
internal fun HomeScreen(
    settings: Settings,
    protection: Protection,
    runtimeError: String?,
    notificationsAllowed: Boolean,
    onEnableAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onChooseApps: () -> Unit,
    onSettings: () -> Unit,
    onApp: (String) -> Unit,
    pauses: Map<String, PauseState> = emptyMap(),
    nowEpochMs: Long = System.currentTimeMillis(),
    onEndPause: (String) -> Unit = {},
    stats: BreathStats = BreathStats(),
    choices: BreathChoices = BreathChoices(),
    onStats: () -> Unit = {},
    updateCard: (@Composable () -> Unit)? = null,
) {
    val appCount = settings.apps.size
    val catalog = appCatalog()
    val use24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val zone = ZoneId.systemDefault()
    val today = localDayKey(nowEpochMs, zone)
    val scope = rememberCoroutineScope()
    val appsSection = remember { BringIntoViewRequester() }

    val healthy = protection == Protection.On && appCount > 0
    val setup = setupProgress(protection, hasApps = appCount > 0, hasBreathed = !stats.isEmpty)
    val title = if (healthy) {
        null
    } else if (setup != null) {
        setupTitle(setup)
    } else {
        when (protection) {
            Protection.Off -> "Off for now"
            Protection.Broken, Protection.CallUnavailable -> "Needs attention"
            Protection.CallActive -> "Giving your call room"
            Protection.On -> "Ready when you are"
        }
    }
    val header: (@Composable ColumnScope.() -> Unit)? = if (healthy) {
        {
            BreathedHeader(
                stats = stats,
                today = today,
                appCount = appCount,
                restingUntil = restingUntil(settings, nowEpochMs, zone, use24Hour),
                notificationsAllowed = notificationsAllowed,
                firstAppLabel = settings.apps.keys.singleOrNull()?.let(catalog::label),
                onShowApps = { scope.launch { appsSection.bringIntoView() } },
            )
            // Nothing has been chosen before the first breath, so the card waits for one.
            if (!stats.isEmpty || choices.total > 0) {
                Spacer(Modifier.height(12.dp))
                ChoicesCard(choices, settings, onOpen = onStats)
            }
        }
    } else {
        null
    }

    Page(
        title = title,
        onBack = null,
        eyebrow = "Speedbreaker",
        action = { BarAction(Glyphs.Settings, "Settings", onSettings) },
        header = header,
    ) {
        ActivePausesSection(pauses, nowEpochMs, onEndPause)

        if (setup != null) {
            SetupSteps(
                progress = setup,
                onEnableAccessibility = onEnableAccessibility,
                onOpenAppInfo = onOpenAppInfo,
                onChooseApps = onChooseApps,
            )
        } else {
            StatusPanel(
                protection = protection,
                runtimeError = runtimeError,
                hasApps = appCount > 0,
                onEnableAccessibility = onEnableAccessibility,
                onOpenAppInfo = onOpenAppInfo,
                onChooseApps = onChooseApps,
            )
        }

        // Repairs lead the page, so the total shrinks to one row after them. It still opens the
        // full page: what was counted stays readable while breaths are off.
        if (!healthy && (!stats.isEmpty || choices.total > 0)) {
            Section(title = null) {
                NavRow(
                    title = "Your breaths",
                    summary = if (stats.isEmpty) null else compactBreathLine(stats),
                    onClick = onStats,
                )
            }
        }

        updateCard?.invoke()

        // While choosing apps is the open setup step, its button is the way in; a second row would repeat it.
        if (setup?.current != 2) Section(
            title = "Apps",
            modifier = Modifier.bringIntoViewRequester(appsSection),
            footnote = if (appCount == 0) "Nothing is chosen until you pick it." else null,
        ) {
            settings.apps.entries
                .sortedBy { catalog.label(it.key).lowercase() }
                .forEach { (packageName, policy) ->
                    val label = catalog.label(packageName)
                    NavRow(
                        title = label,
                        summary = appSummary(policy, settings, use24Hour),
                        onClick = { onApp(packageName) },
                        leading = { AppGlyph(packageName, label) },
                    )
                }
            NavRow(
                title = if (appCount == 0) "Choose apps" else "Add or remove apps",
                onClick = onChooseApps,
                leading = { LeadingGlyphCircle() },
            )
        }
    }
}

@Composable
private fun LeadingGlyphCircle() {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.size(40.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Glyphs.Plus, contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun StatusPanel(
    protection: Protection,
    runtimeError: String?,
    hasApps: Boolean,
    onEnableAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onChooseApps: () -> Unit,
) {
    when (protection) {
        Protection.Off -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Notice(
                tone = NoticeTone.Repair,
                text = "Speedbreaker is switched off in Accessibility, so no breaths appear. Your settings are kept.",
            )
            AccessibilityActions(onEnableAccessibility, onOpenAppInfo)
        }
        Protection.Broken -> Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Notice(
                tone = NoticeTone.Repair,
                text = runtimeError ?: "Accessibility is on, but Speedbreaker hasn’t connected. " +
                    "Turning it off and on again usually helps.",
            )
            PrimaryAction("Open Accessibility", onEnableAccessibility, Modifier.fillMaxWidth())
        }
        Protection.CallUnavailable -> Notice(
            tone = NoticeTone.Repair,
            text = "Android’s call check is unavailable, so breaths are off. " +
                "Your settings are kept. Try restarting your phone.",
        )
        Protection.CallActive -> Notice(
            tone = NoticeTone.Calm,
            text = "No breaths while Android reports a call or call audio. They come back when it ends.",
        )
        // With apps chosen, the header already says Speedbreaker is on.
        Protection.On -> if (!hasApps) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(
                    text = "Accessibility is connected. Choose the apps that pull at you.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PrimaryAction("Choose apps", onChooseApps, Modifier.fillMaxWidth())
            }
        }
    }
}

/* ---------- First-time setup ---------- */

/**
 * The two things a new person does before the first breath, in order. The step to do next is
 * open, with its reason and its one button; finished steps keep a moss tick. It gives way to the
 * ordinary status as soon as a breath has been taken, so a later repair never reads as setup.
 */
@Composable
private fun SetupSteps(
    progress: SetupProgress,
    onEnableAccessibility: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onChooseApps: () -> Unit,
) {
    val serviceName = stringResource(R.string.accessibility_service_label)
    Section(title = null) {
        Tile {
            SetupStep(1, "Turn on Speedbreaker in Accessibility", progress.accessibility, progress.current == 1) {
                StepText(
                    "This is how Speedbreaker sees which app is on screen and shows the breath. On the next " +
                        "screen, find “$serviceName” (often under Installed apps or Downloaded apps) and " +
                        "switch it on. Android shows its full-control warning for every app of this kind. " +
                        "Speedbreaker then opens again by itself.",
                )
                AccessibilityActions(onEnableAccessibility, onOpenAppInfo)
            }
        }
        Tile {
            SetupStep(2, "Choose your apps", progress.apps, progress.current == 2) {
                StepText("Pick the apps that pull at you. Opening one starts a breath.")
                PrimaryAction("Choose apps", onChooseApps, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SetupStep(
    number: Int,
    title: String,
    done: Boolean,
    current: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val state = when {
        done -> "done"
        current -> "next"
        else -> "later"
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
        Row(
            modifier = Modifier.clearAndSetSemantics { contentDescription = "Step $number of 2, $state. $title" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = CircleShape,
                color = when {
                    done -> colors.tertiaryContainer
                    current -> colors.primary
                    else -> colors.surfaceContainerHighest
                },
                contentColor = when {
                    done -> colors.onTertiaryContainer
                    current -> colors.onPrimary
                    else -> colors.onSurfaceVariant
                },
                modifier = Modifier.size(28.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (done) {
                        Icon(Glyphs.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    } else {
                        Text("$number", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (done || current) colors.onSurface else colors.onSurfaceVariant,
            )
        }
        if (current) {
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(16.dp), content = content)
        }
    }
}

@Composable
private fun StepText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** The Accessibility button with the way round Android's restricted-setting block. */
@Composable
private fun ColumnScope.AccessibilityActions(onEnableAccessibility: () -> Unit, onOpenAppInfo: () -> Unit) {
    PrimaryAction("Turn on in Accessibility", onEnableAccessibility, Modifier.fillMaxWidth())
    Text(
        text = "If Android says the setting is restricted: open app info, tap ⋮ → Allow restricted settings, " +
            "confirm it’s you, then come back and turn it on.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    QuietAction("Open app info", onOpenAppInfo)
}

internal enum class NoticeTone { Calm, Repair }

/** A status sentence led by a dot: moss when all is well, brick when something needs fixing. */
@Composable
internal fun Notice(tone: NoticeTone, text: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = if (tone == NoticeTone.Repair) colors.errorContainer else colors.tertiaryContainer,
        contentColor = if (tone == NoticeTone.Repair) colors.onErrorContainer else colors.onTertiaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.Top) {
            StatusDot(
                color = if (tone == NoticeTone.Repair) colors.error else colors.tertiary,
                modifier = Modifier.padding(top = 7.dp),
            )
            Spacer(Modifier.size(14.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}
