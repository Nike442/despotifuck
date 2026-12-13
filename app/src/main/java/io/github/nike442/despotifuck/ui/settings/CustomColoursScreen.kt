package io.github.nike442.despotifuck.ui.settings

import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfText
import io.github.nike442.despotifuck.ui.theme.Hsv
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset

/**
 * Settings → Customization → Custom (M7): Niko picks the background's top colour and the colour under it. The
 * screen's own background is the live result. Colours are shown (and used) darkened as far as the text needs.
 */
@Composable
fun CustomColoursScreen(custom: Customization, onChange: ((Customization) -> Customization) -> Unit) {
    var editingTop by remember { mutableStateOf(true) }
    // the hue, shade and brightness being edited, kept here so a grey or black colour doesn't lose its hue
    var hsv by remember(editingTop) {
        mutableStateOf(Hsv.of(if (editingTop) custom.customTop else custom.customMid).toList())
    }
    fun pick(h: Float, s: Float, v: Float) {
        hsv = listOf(h, s, v)
        val argb = Hsv.toArgb(h, s, v)
        onChange {
            if (editingTop) it.copy(gradient = CUSTOM_GRADIENT, customTop = argb)
            else it.copy(gradient = CUSTOM_GRADIENT, customMid = argb)
        }
    }
    val shown = customWash(custom)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text("Custom colours", style = DsfText.PageHeading, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
        Text("Colours are darkened when needed, so the text stays readable.", style = DsfText.RowSubtitle)
        Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ColourChoice("Top", Color(shown.top), selected = editingTop) { editingTop = true }
            ColourChoice("Under it", Color(shown.mid), selected = !editingTop) { editingTop = false }
        }
        val (h, s, v) = hsv
        // a drag must not start in the edges' Back gesture zone (it would go Back): keep the picker out of it
        val gestures = WindowInsets.systemGestures.asPaddingValues()
        val dir = LocalLayoutDirection.current
        val clear = (maxOf(gestures.calculateLeftPadding(dir), gestures.calculateRightPadding(dir)) - 16.dp).coerceAtLeast(0.dp)
        Column(Modifier.padding(horizontal = clear)) {
            ShadeSquare(h, s, v) { ns, nv -> pick(h, ns, nv) }
            Spacer(Modifier.height(20.dp))
            HueBar(h) { nh -> pick(nh, s, v) }
        }
        Spacer(Modifier.height(16.dp + LocalBottomInset.current))
    }
}

@Composable
private fun ColourChoice(label: String, colour: Color, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(64.dp).background(colour, shape)
                .border(if (selected) 3.dp else 1.dp, if (selected) DsfColors.Accent else Color.White.copy(alpha = 0.3f), shape),
        )
        Text(label, fontSize = 13.sp, color = if (selected) DsfColors.Text else DsfColors.TextSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}

/** A tap or drag reports where it is, as fractions 0…1 of the width and height. */
@Composable
private fun Modifier.picks(onPick: (x: Float, y: Float) -> Unit): Modifier {
    val latest by rememberUpdatedState(onPick)
    return pointerInput(Unit) {
        fun report(p: Offset, size: IntSize) =
            latest((p.x / size.width).coerceIn(0f, 1f), (p.y / size.height).coerceIn(0f, 1f))
        awaitEachGesture {
            val down = awaitFirstDown()
            report(down.position, size)
            down.consume()
            drag(down.id) {
                report(it.position, size)
                it.consume()
            }
        }
    }
}

/** Shade (left to right) and brightness (top to bottom) of [hue]; the ring marks [s], [v]. */
@Composable
private fun ShadeSquare(hue: Float, s: Float, v: Float, onPick: (s: Float, v: Float) -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(12.dp))
            .drawBehind {
                drawRect(Brush.horizontalGradient(listOf(Color.White, Color(Hsv.toArgb(hue, 1f, 1f)))))
                drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                val at = Offset(s * size.width, (1f - v) * size.height)
                drawCircle(Color.Black.copy(alpha = 0.5f), radius = 13.dp.toPx(), center = at, style = Stroke(5.dp.toPx()))
                drawCircle(Color.White, radius = 12.dp.toPx(), center = at, style = Stroke(3.dp.toPx()))
            }
            .picks { x, y -> onPick(x, 1f - y) },
    )
}

private val HueStops = (0..6).map { Color(Hsv.toArgb(it * 60f, 1f, 1f)) }

/** The hues, red to red; the ring marks [hue]. */
@Composable
private fun HueBar(hue: Float, onPick: (hue: Float) -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(32.dp).clip(RoundedCornerShape(16.dp))
            .drawBehind {
                drawRect(Brush.horizontalGradient(HueStops))
                val at = Offset(hue / 360f * size.width, size.height / 2f)
                drawCircle(Color.Black.copy(alpha = 0.5f), radius = 13.dp.toPx(), center = at, style = Stroke(5.dp.toPx()))
                drawCircle(Color.White, radius = 12.dp.toPx(), center = at, style = Stroke(3.dp.toPx()))
            }
            .picks { x, _ -> onPick(x * 360f) },
    )
}
