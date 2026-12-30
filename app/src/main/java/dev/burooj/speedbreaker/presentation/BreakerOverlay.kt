package dev.burooj.speedbreaker.presentation

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.StartOffsetType
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.burooj.speedbreaker.enforcement.Breaker
import dev.burooj.speedbreaker.enforcement.Choice
import dev.burooj.speedbreaker.enforcement.Trigger
import dev.burooj.speedbreaker.model.Redirects
import dev.burooj.speedbreaker.presentation.components.AppGlyph
import dev.burooj.speedbreaker.presentation.components.Eyebrow
import dev.burooj.speedbreaker.presentation.components.pressShape
import dev.burooj.speedbreaker.presentation.components.pressShapeDp
import dev.burooj.speedbreaker.presentation.theme.Motion
import dev.burooj.speedbreaker.presentation.theme.SpeedbreakerTheme
import kotlinx.coroutines.delay
import kotlin.math.ceil
import kotlin.math.roundToLong

internal data class RedirectDestination(
    val packageName: String,
    val label: String,
)

/*
 * The breath is the whole screen for the first eight seconds. When the hard
 * lock lifts, controls become available immediately while the orb draws back
 * and the reflection arrives.
 */
@Composable
internal fun BreakerOverlay(
    breaker: Breaker,
    targetLabel: String,
    nowElapsedMs: Long,
    pauseTokensLeft: Int,
    pauseResetLabel: String,
    pauseAvailable: Boolean,
    redirects: List<RedirectDestination>,
    motionEnabled: Boolean,
    onChoice: (Choice) -> Unit,
) = key(breaker.packageName, breaker.startedElapsedMs) {
    val elapsedMs = (nowElapsedMs - breaker.startedElapsedMs).coerceAtLeast(0L)
    val breathTotalMs = breaker.breathSeconds * 1_000L
    val moment = BreathMoment(
        elapsedMs = elapsedMs,
        unlocked = elapsedMs >= HARD_LOCK_MS,
        breathRemainingMs = (breathTotalMs - elapsedMs).coerceAtLeast(0L),
        progress = breathProgress(0L, elapsedMs, breathTotalMs),
        startedElapsedMs = breaker.startedElapsedMs,
        totalMs = breathTotalMs,
    )

    SpeedbreakerTheme {
        Surface(
            color = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.fillMaxSize(),
        ) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val layout = OverlayLayout.from(maxWidth, maxHeight)
                val header: @Composable () -> Unit = {
                    OverlayHeader(
                        targetLabel = targetLabel,
                        trigger = breaker.trigger,
                        unlocked = moment.unlocked,
                        pauseTokensLeft = pauseTokensLeft,
                        pauseResetLabel = pauseResetLabel,
                        pauseAvailable = pauseAvailable,
                        motionEnabled = motionEnabled,
                        onPause = { onChoice(Choice.Pause) },
                    )
                }
                val breath: @Composable () -> Unit = {
                    BreathColumn(moment, layout, motionEnabled)
                }
                val choices: @Composable () -> Unit = {
                    Choices(
                        moment = moment,
                        redirects = redirects.takeIf { destinations ->
                            Redirects.isValid(destinations.map { it.packageName })
                        }.orEmpty(),
                        motionEnabled = motionEnabled,
                        onChoice = onChoice,
                    )
                }
                if (layout.sideBySide) {
                    SideBySide(maxHeight, header, breath, choices, moment.unlocked)
                } else {
                    Stacked(maxHeight, header, breath, choices)
                }
                BreathStatuses(moment)
            }
        }
    }
}

@Composable
private fun BreathStatuses(moment: BreathMoment) {
    // Compose compares only nodes present in both accessibility snapshots. Place empty
    // leaves first, then post behind the initial semantics check, even on a late attach.
    val view = LocalView.current
    var ready by remember(view) { mutableStateOf(false) }
    val unlocked = ready && moment.unlocked
    val unlockedTogether = remember(unlocked) { moment.breathComplete }
    Column(Modifier.onGloballyPositioned { if (!ready) view.post { ready = true } }) {
        // Separate sources avoid rate-limiting the next gate. Keep the first readable if
        // already focused, but skip it when both gates became available together.
        if (moment.totalMs > HARD_LOCK_MS) {
            BreathStatus(if (unlocked && !unlockedTogether) "Choices are available." else null)
        }
        // The completion message stands alone if earlier speech is still queued.
        BreathStatus(
            if (unlocked && moment.breathComplete) {
                "Breath complete. Choices are available, including Continue."
            } else null,
        )
    }
}

@Composable
private fun BreathStatus(message: String?) {
    Spacer(
        Modifier.size(16.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            if (message != null) contentDescription = message
        },
    )
}

private data class BreathMoment(
    val elapsedMs: Long,
    val unlocked: Boolean,
    val breathRemainingMs: Long,
    val progress: Float,
    val startedElapsedMs: Long,
    val totalMs: Long,
) {
    val breathComplete: Boolean get() = breathRemainingMs == 0L
    val inhaling: Boolean get() = (elapsedMs / BREATH_HALF_MS) % 2 == 0L
}

private data class OverlayLayout(
    val sideBySide: Boolean,
    val lockedOrb: Dp,
    val openOrb: Dp,
    val showCue: Boolean,
) {
    companion object {
        fun from(width: Dp, height: Dp): OverlayLayout {
            val sideBySide = width > height && width >= 560.dp
            val short = height < 520.dp
            val basis = if (sideBySide) minOf(width * 0.4f, height * 0.62f) else minOf(width * 0.66f, height * 0.36f)
            val locked = basis.coerceIn(88.dp, 300.dp)
            val open = when {
                sideBySide -> locked
                short -> (locked * 0.5f).coerceAtLeast(72.dp)
                else -> (locked * 0.62f).coerceAtLeast(96.dp)
            }
            return OverlayLayout(sideBySide, locked, open, showCue = !short || sideBySide)
        }
    }
}

@Composable
private fun Stacked(
    maxHeight: Dp,
    header: @Composable () -> Unit,
    breath: @Composable () -> Unit,
    choices: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .heightIn(min = maxHeight)
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        header()
        Box(Modifier.padding(vertical = 20.dp), contentAlignment = Alignment.Center) { breath() }
        Box(Modifier.widthIn(max = 520.dp).fillMaxWidth()) { choices() }
    }
}

@Composable
private fun SideBySide(
    maxHeight: Dp,
    header: @Composable () -> Unit,
    breath: @Composable () -> Unit,
    choices: @Composable () -> Unit,
    unlocked: Boolean,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 16.dp)) {
        header()
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) { breath() }
            if (unlocked) {
                Column(
                    modifier = Modifier
                        .weight(1.15f)
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight - 88.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { choices() }
            }
        }
    }
}

/* ---------- Header ---------- */

@Composable
private fun OverlayHeader(
    targetLabel: String,
    trigger: Trigger,
    unlocked: Boolean,
    pauseTokensLeft: Int,
    pauseResetLabel: String,
    pauseAvailable: Boolean,
    motionEnabled: Boolean,
    onPause: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Eyebrow(targetLabel)
            Text(
                text = if (trigger == Trigger.OPENING) "Opening" else "Checking in",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        if (unlocked) {
            PausePill(pauseTokensLeft, pauseResetLabel, pauseAvailable, onPause)
        }
    }
}

@Composable
private fun PausePill(
    tokensLeft: Int,
    resetLabel: String,
    available: Boolean,
    onPause: () -> Unit,
) {
    val enabled = tokensLeft > 0 && available
    val label = when {
        tokensLeft <= 0 -> "No pauses left · $resetLabel"
        !available -> "Pause needs notifications"
        else -> "Pause 15 min · $tokensLeft left"
    }
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onPause,
        enabled = enabled,
        shape = pressShape(interaction),
        interactionSource = interaction,
        color = if (enabled) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.background,
        contentColor = if (enabled) {
            MaterialTheme.colorScheme.onSurface
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        modifier = Modifier
            .padding(start = 12.dp)
            .widthIn(max = 220.dp)
            .heightIn(min = 40.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

/* ---------- Breath ---------- */

@Composable
private fun BreathColumn(moment: BreathMoment, layout: OverlayLayout, motionEnabled: Boolean) {
    val orbSize by animateDpAsState(
        targetValue = if (moment.unlocked) layout.openOrb else layout.lockedOrb,
        animationSpec = Motion.orSnap(motionEnabled, Motion.spatialSlow()),
        label = "orb size",
    )
    val view = LocalView.current
    val remainingMs by rememberUpdatedState(moment.breathRemainingMs)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        BreathOrb(
            size = orbSize,
            elapsedMs = moment.elapsedMs,
            progress = moment.progress,
            startedElapsedMs = moment.startedElapsedMs,
            totalMs = moment.totalMs,
            breathComplete = moment.breathComplete,
            motionEnabled = motionEnabled,
            modifier = Modifier.semantics {
                contentDescription = "Breath timer"
                onClick(label = "Check remaining time") {
                    // Only an explicit request gets a one-shot reply. Don't leave a stale
                    // snapshot on the orb or update the focused node on each tick.
                    @Suppress("DEPRECATION")
                    view.announceForAccessibility(remainingTimeMessage(remainingMs))
                    true
                }
            },
        )
        if (layout.showCue) {
            Box(Modifier.padding(top = 20.dp).height(28.dp), contentAlignment = Alignment.Center) {
                BreathCue(moment, motionEnabled)
            }
        }
    }
}

@Composable
private fun BreathCue(moment: BreathMoment, motionEnabled: Boolean) {
    val cue = when {
        moment.breathComplete -> ""
        !motionEnabled -> "Breathe slowly"
        moment.inhaling -> "Breathe in"
        else -> "Breathe out"
    }
    Crossfade(
        targetState = cue,
        animationSpec = Motion.orSnap(motionEnabled, Motion.effectsSlow()),
        label = "breath cue",
    ) { text ->
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BreathOrb(
    size: Dp,
    elapsedMs: Long,
    progress: Float,
    startedElapsedMs: Long,
    totalMs: Long,
    breathComplete: Boolean,
    motionEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val swell = if (LocalStillBreath.current) {
        stillSwell(elapsedMs)
    } else if (motionEnabled) {
        // Anchor the loop to the breaker's start so the cue words and the orb agree.
        val startOffset = remember { (elapsedMs % (BREATH_HALF_MS * 2)).toInt() }
        val transition = rememberInfiniteTransition(label = "breath")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(BREATH_HALF_MS.toInt(), easing = BreathEasing),
                repeatMode = RepeatMode.Reverse,
                initialStartOffset = StartOffset(startOffset, StartOffsetType.FastForward),
            ),
            label = "swell",
        )
        value
    } else {
        0.6f
    }
    // The service tick is coarse and uneven, so the arc follows the frame clock instead,
    // recomputed from the breath's real start each frame. Reduced motion, previews and
    // screenshot renders keep the tick-derived value.
    val live = motionEnabled && !breathComplete &&
        !LocalStillBreath.current && !LocalInspectionMode.current
    val frameProgress = remember(live, startedElapsedMs, totalMs) {
        mutableFloatStateOf(
            if (live) breathProgress(startedElapsedMs, SystemClock.elapsedRealtime(), totalMs) else progress,
        )
    }
    LaunchedEffect(live, startedElapsedMs, totalMs) {
        if (!live) return@LaunchedEffect
        while (true) {
            val value = breathProgress(startedElapsedMs, SystemClock.elapsedRealtime(), totalMs)
            frameProgress.floatValue = value
            if (value >= 1f) break
            withFrameNanos { }
        }
    }
    val arcAlpha by animateFloatAsState(
        targetValue = if (breathComplete) 0f else 1f,
        animationSpec = Motion.orSnap(motionEnabled, Motion.effectsSlow()),
        label = "arc fade",
    )
    val ink = MaterialTheme.colorScheme.onBackground
    val track = MaterialTheme.colorScheme.outlineVariant

    Canvas(modifier.size(size)) {
        val outer = this.size.minDimension / 2f
        val arcStroke = 2.dp.toPx()
        val arcRadius = outer - arcStroke
        val room = arcRadius - 10.dp.toPx()
        val disc = room * (0.56f + 0.44f * swell)

        drawCircle(color = ink.copy(alpha = 0.035f), radius = room)
        drawCircle(color = ink.copy(alpha = 0.07f + 0.05f * swell), radius = disc)
        drawCircle(
            color = ink.copy(alpha = 0.55f),
            radius = disc,
            style = Stroke(width = 1.25.dp.toPx()),
        )
        drawCircle(color = ink.copy(alpha = 0.85f), radius = 3.dp.toPx())

        if (arcAlpha > 0f) {
            val topLeft = Offset(center.x - arcRadius, center.y - arcRadius)
            val arcSize = Size(arcRadius * 2, arcRadius * 2)
            drawArc(
                color = track.copy(alpha = arcAlpha),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = arcStroke),
            )
            drawArc(
                color = ink.copy(alpha = 0.8f * arcAlpha),
                startAngle = -90f,
                sweepAngle = 360f * if (live) frameProgress.floatValue else progress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = arcStroke, cap = StrokeCap.Round),
            )
        }
    }
}

/* ---------- Reflection and choices ---------- */

@Composable
private fun Choices(
    moment: BreathMoment,
    redirects: List<RedirectDestination>,
    motionEnabled: Boolean,
    onChoice: (Choice) -> Unit,
) {
    // Controls enter at the hard-lock boundary. Motion must never add waiting
    // time or collapse the hit areas after the engine has unlocked choices.
    if (moment.unlocked) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Reveal(visible = true, initiallyVisible = false, delayMs = 150, motionEnabled = motionEnabled) {
                Text(
                    text = "What are you here for?",
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 28.dp)
                        .semantics { heading() },
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ChoiceButton(
                    text = if (moment.breathComplete) {
                        "Continue"
                    } else {
                        "Continue in ${remainingSeconds(moment.breathRemainingMs)}s"
                    },
                    spokenLabel = "Continue",
                    enabled = moment.breathComplete,
                    onClick = { onChoice(Choice.Continue) },
                    modifier = Modifier.weight(1f),
                )
                ChoiceButton(
                    text = "Leave",
                    enabled = true,
                    onClick = { onChoice(Choice.Leave) },
                    modifier = Modifier.weight(1f),
                )
            }
            if (redirects.isNotEmpty()) {
                RedirectTiles(redirects, onChoice)
            }
        }
    }
}

/** Continue and Leave share one weight: neither is the "right" answer. */
@Composable
private fun ChoiceButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    spokenLabel: String = text,
) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 60.dp),
        shape = pressShape(interaction),
        interactionSource = interaction,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        elevation = null,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        ),
    ) {
        Text(
            text = text,
            // Focus on the disabled button also hears changes to the child Text.
            modifier = if (spokenLabel == text) Modifier else Modifier.semantics {
                this.text = AnnotatedString(spokenLabel)
            },
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

private val RedirectTilePadding = 6.dp
private val RedirectIconSize = 44.dp

@Composable
private fun RedirectTiles(redirects: List<RedirectDestination>, onChoice: (Choice) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 24.dp)) {
        // Keep one row when every label fits. Use the actual choices pane width in landscape.
        val gap = 8.dp
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val style = MaterialTheme.typography.labelMedium
        val widest = redirects.maxOf { measurer.measure(it.label, style).size.width }
        val tileWidth = maxOf(RedirectIconSize, with(LocalDensity.current) { widest.toDp() }) +
            RedirectTilePadding * 2
        val columns = when {
            tileWidth * redirects.size + gap * (redirects.size - 1) <= maxWidth -> redirects.size
            tileWidth * 2 + gap <= maxWidth -> 2
            else -> 1
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            Eyebrow("Or go to", Modifier.padding(start = 4.dp, bottom = 2.dp))
            redirects.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { destination ->
                        RedirectTile(
                            destination = destination,
                            onClick = { onChoice(Choice.Redirect(destination.packageName)) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RedirectTile(
    destination: RedirectDestination,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        shape = pressShapeDp(interaction, rest = 20.dp, pressed = 12.dp),
        interactionSource = interaction,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .heightIn(min = 92.dp)
            .semantics { onClick(label = "Open ${destination.label}") { onClick(); true } },
    ) {
        Column(
            modifier = Modifier.padding(horizontal = RedirectTilePadding, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppGlyph(destination.packageName, destination.label, size = RedirectIconSize)
            Spacer(Modifier.height(8.dp))
            Text(
                text = destination.label,
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Only the reflection prompt waits. Never scale the hard lock or the action gates. */
internal fun revealDelayMs(delayMs: Int, scale: MotionDurationScale?): Long =
    (delayMs * (scale?.scaleFactor ?: 1f)).roundToLong()

/**
 * Fades (and, with motion on, gently rises) content in after [delayMs].
 * Springs have no built-in delay, so the stagger holds the target back instead.
 */
@Composable
private fun Reveal(
    visible: Boolean,
    delayMs: Int,
    motionEnabled: Boolean,
    rise: Boolean = true,
    initiallyVisible: Boolean = visible,
    content: @Composable AnimatedVisibilityScope.() -> Unit,
) {
    val state = remember { MutableTransitionState(initiallyVisible) }
    val stagger = motionEnabled && !LocalStillBreath.current
    LaunchedEffect(visible, stagger) {
        if (visible && stagger && !state.currentState) {
            delay(revealDelayMs(delayMs, coroutineContext[MotionDurationScale]))
        }
        state.targetState = visible
    }
    val enter = if (!motionEnabled) {
        fadeIn(Motion.effectsFast())
    } else if (rise) {
        fadeIn(Motion.effectsSlow()) + slideInVertically(Motion.spatial()) { it / 5 }
    } else {
        fadeIn(Motion.effectsSlow())
    }
    AnimatedVisibility(visibleState = state, enter = enter, content = content)
}

/**
 * Holds the breath at the exact point [elapsedMs] implies instead of animating.
 * Previews and screenshot renders set this: an endless animation never lets a
 * test clock settle.
 */
internal val LocalStillBreath = staticCompositionLocalOf { false }

private fun stillSwell(elapsedMs: Long): Float {
    val half = BREATH_HALF_MS.toFloat()
    val cycle = elapsedMs % (BREATH_HALF_MS * 2)
    val fraction = if (cycle < BREATH_HALF_MS) cycle / half else 2f - cycle / half
    return BreathEasing.transform(fraction)
}

/** Share of the breath done at [nowElapsedMs]; always derived from the start, never accumulated. */
internal fun breathProgress(startedElapsedMs: Long, nowElapsedMs: Long, totalMs: Long): Float =
    if (totalMs <= 0L) 1f else ((nowElapsedMs - startedElapsedMs).toFloat() / totalMs).coerceIn(0f, 1f)

private fun remainingSeconds(milliseconds: Long): Int =
    ceil(milliseconds / 1_000.0).toInt().coerceAtLeast(0)

private fun remainingTimeMessage(milliseconds: Long): String =
    when (val seconds = remainingSeconds(milliseconds)) {
        0 -> "Breath complete"
        1 -> "1 second remaining"
        else -> "$seconds seconds remaining"
    }

private val BreathEasing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
private const val BREATH_HALF_MS = 4_000L
private const val HARD_LOCK_MS = 8_000L
