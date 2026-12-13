package io.github.nike442.despotifuck.ui.theme

import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

/** How the mini-player and the tab bar look (M7 Customization): frosted glass, or the same plum, solid. */
enum class PanelLook { FROSTED, SOLID }

/** The chosen [PanelLook] (set by AppShell from the saved customization). */
val LocalPanelLook = staticCompositionLocalOf { PanelLook.FROSTED }

/** The screens' shared blur source (set by AppShell); null where nothing is behind to blur. */
val LocalHaze = staticCompositionLocalOf<HazeState?> { null }

/** How tall the floating mini-player + tab bar (+ navigation bar) are: every list adds it to its bottom padding. */
val LocalBottomInset = compositionLocalOf { 0.dp }

/** M6 "Frosted" (Niko's pick from the sketch): a dark, slightly see-through tint over a strong blur. */
private val FrostTint = Color(PanelColors.TINT)
private val SolidFill = Color(PanelColors.SOLID)
private val FrostEdge = Color.White.copy(alpha = 0.12f)
private val CardFill = Color.White.copy(alpha = 0.09f)

val FrostStyle: HazeBlurStyle = HazeBlurStyle {
    blurRadius(22.dp)
    colorEffects(listOf(HazeColorEffect.tint(FrostTint)))
    noiseFactor(0.08f)
}

/**
 * A frosted panel: what's behind it blurred and tinted, with a faint light edge ([edge] false for the tab bar).
 * With the Solid look (M7) it is the same plum, not see-through, with the same edge; [followsLook] false keeps it
 * frosted anyway (the Undo message: the Look setting is for the tab bar and the mini-player).
 */
@Composable
fun Modifier.frosted(shape: Shape, edge: Boolean = true, followsLook: Boolean = true): Modifier {
    val haze = LocalHaze.current
    val clipped = this.clip(shape)
    val glass = when (panelFill(LocalPanelLook.current, haze != null, followsLook)) {
        PanelFill.SOLID -> clipped.background(SolidFill)
        PanelFill.BLUR -> clipped.hazeBlur(input = HazeInput.Sources(haze!!), style = FrostStyle)
        PanelFill.TINT -> clipped.background(FrostTint)
    }
    return if (edge) glass.border(1.dp, FrostEdge, shape) else glass
}

/**
 * Sheets and dialogs open in a window of their own, where Haze can't see the screens (tried 2026-12-10: the song
 * menu didn't show). So their window blurs everything behind it instead (Android 12+, when the phone allows window
 * blur), under this deep tint, which keeps them readable where it can't: Niko's phone has window blur off
 * (`dumpsys window`: mBlurEnabled=false, 2026-12-10), so there the sheets are this tint with the light edge.
 */
val FrostSheetTint = Color(0xF21E1622)

/** Call inside a sheet's or dialog's content: its window blurs what's behind it. */
@Composable
fun FrostBehindWindow(radius: Dp = 28.dp) {
    val view = LocalView.current
    val px = with(LocalDensity.current) { radius.roundToPx() }
    DisposableEffect(view) {
        val root = view.rootView
        val lp = root.layoutParams as? WindowManager.LayoutParams
        val wm = view.context.getSystemService(WindowManager::class.java)
        if (Build.VERSION.SDK_INT >= 31 && lp != null && wm != null && wm.isCrossWindowBlurEnabled) {
            lp.flags = lp.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            lp.blurBehindRadius = px
            runCatching { wm.updateViewLayout(root, lp) }
        }
        onDispose { }
    }
}

/** A card that sits only over the wash (nothing busy behind it to blur): a light see-through fill and the edge. */
fun Modifier.frostCard(shape: Shape): Modifier = this.clip(shape).background(CardFill).border(1.dp, FrostEdge, shape)
