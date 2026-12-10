package io.github.nike442.despotifuck.ui.nowplaying

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** The wave front's top edge: below the bottom at [progress] 0, above the top at 1, a gentle sine drifting sideways. */
object WaveEdge {
    fun y(x: Float, width: Float, height: Float, progress: Float, amplitude: Float): Float {
        val wavelength = width * 2 / 3
        val base = (height + amplitude) - progress * (height + 2 * amplitude)
        val phase = progress * PI.toFloat()
        return base + amplitude * sin(2 * PI.toFloat() * x / wavelength + phase)
    }
}

private const val WAVE_MS = 900
private const val STEPS = 48

/**
 * When [key] of [target] changes, the new content is uncovered by a wave rising from the bottom (900 ms) while the
 * old one stays still underneath. [content] draws from the state it's given, so the old song keeps its own picture.
 */
@Composable
fun <T> WaveReveal(target: T, key: (T) -> Any?, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val amplitude = with(LocalDensity.current) { 14.dp.toPx() }
    val line = with(LocalDensity.current) { 2.dp.toPx() }
    AnimatedContent(
        targetState = target,
        modifier = modifier,
        contentKey = key,
        transitionSpec = {
            (EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished).apply { targetContentZIndex = 1f }
        },
        label = "wave",
    ) { state ->
        val progress = transition.animateFloat(
            transitionSpec = { tween(WAVE_MS, easing = FastOutSlowInEasing) },
            label = "wave-progress",
        ) { s -> if (s == EnterExitState.PreEnter) 0f else 1f }
        Box(Modifier.waveClip(progress, amplitude, line)) { content(state) }
    }
}

private fun Modifier.waveClip(progress: State<Float>, amplitude: Float, line: Float): Modifier = drawWithContent {
    val p = progress.value
    if (p >= 1f) {
        drawContent()
        return@drawWithContent
    }
    val w = size.width
    val h = size.height
    val xs = (0..STEPS).map { min(it * w / STEPS, w) }
    val edge = Path()
    val below = Path()
    xs.forEachIndexed { i, x ->
        val y = WaveEdge.y(x, w, h, p, amplitude)
        if (i == 0) {
            edge.moveTo(x, y)
            below.moveTo(x, y)
        } else {
            edge.lineTo(x, y)
            below.lineTo(x, y)
        }
    }
    below.lineTo(w, h + 2 * amplitude)
    below.lineTo(0f, h + 2 * amplitude)
    below.close()
    clipPath(below) { this@drawWithContent.drawContent() }
    drawPath(edge, Color.White.copy(alpha = 0.4f), style = Stroke(width = line))
}

/**
 * Holds a new song back from the wave until its picture has arrived (Gecko sends the title first and the cover a
 * moment later), or until [ART_WAIT_MS] passed; so the wave uncovers the new song's picture, not the old one.
 * Changes within the same song show at once. Main thread only.
 */
class WaveHold<T>(first: T, private val songOf: (T) -> Any?, private val pictureOf: (T) -> Any?) {
    private var shown = first

    /** What to draw now, given the playing song's [now] and whether [ART_WAIT_MS] passed since it started. */
    fun pick(now: T, waited: Boolean): T {
        if (songOf(now) == songOf(shown) || pictureOf(now) !== pictureOf(shown) || waited) shown = now
        return shown
    }

    companion object {
        const val ART_WAIT_MS = 1_500L
    }
}
