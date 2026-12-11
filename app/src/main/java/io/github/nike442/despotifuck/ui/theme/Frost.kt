package io.github.nike442.despotifuck.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** The screens' shared blur source (set by AppShell); null where nothing is behind to blur. */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

/** How tall the floating mini-player + tab bar (+ navigation bar) are: every list adds it to its bottom padding. */
val LocalBottomInset = compositionLocalOf { 0.dp }

/** M6 "Frosted" (Niko's pick from the sketch): a dark, slightly see-through tint over a strong blur. */
private val FrostTint = Color(0x8C1E1622)
private val FrostEdge = Color.White.copy(alpha = 0.12f)
private val CardFill = Color.White.copy(alpha = 0.09f)

val FrostStyle: HazeBlurStyle = HazeBlurStyle {
    blurRadius(22.dp)
    colorEffects(listOf(HazeColorEffect.tint(FrostTint)))
    noiseFactor(0.08f)
}

/** A frosted panel: what's behind it blurred and tinted, with a faint light edge ([edge] false for the tab bar). */
@Composable
fun Modifier.frosted(shape: Shape, edge: Boolean = true): Modifier {
    val haze = LocalHaze.current
    val clipped = this.clip(shape)
    val glass = if (haze != null) clipped.hazeBlur(input = HazeInput.Sources(haze), style = FrostStyle) else clipped.background(FrostTint)
    return if (edge) glass.border(1.dp, FrostEdge, shape) else glass
}

/** A card that sits only over the wash (nothing busy behind it to blur): a light see-through fill and the edge. */
fun Modifier.frostCard(shape: Shape): Modifier = this.clip(shape).background(CardFill).border(1.dp, FrostEdge, shape)
