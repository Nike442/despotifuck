package io.github.nike442.despotifuck.ui.nowplaying

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

val PlayedStart = Color(0xFFFF2D55)
val PlayedEnd = Color(0xFFFF7EB6)

/**
 * The thin seek bar: red-to-pink played part, small round thumb. Drag or tap; [onDrag] follows a drag (null when it's
 * cancelled) and [onRelease] gets where the song should go. Disabled while the length is unknown.
 */
@Composable
fun SeekBar(
    positionMs: Long,
    durationMs: Long,
    onDrag: (Long?) -> Unit,
    onRelease: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = durationMs > 0
    val fraction = if (enabled) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val drag by rememberUpdatedState(onDrag)
    val release by rememberUpdatedState(onRelease)
    val gestures = if (!enabled) {
        Modifier
    } else {
        Modifier
            .pointerInput(durationMs) {
                detectTapGestures { o -> release(SeekMath.target(o.x / size.width, durationMs)) }
            }
            .pointerInput(durationMs) {
                var x = 0f
                var last = 0L
                detectHorizontalDragGestures(
                    onDragStart = { o ->
                        x = o.x
                        last = SeekMath.target(x / size.width, durationMs)
                        drag(last)
                    },
                    onDragEnd = { release(last) },
                    onDragCancel = { drag(null) },
                ) { change, dx ->
                    change.consume()
                    x += dx
                    last = SeekMath.target(x / size.width, durationMs)
                    drag(last)
                }
            }
    }
    Canvas(modifier.fillMaxWidth().height(28.dp).semantics { contentDescription = "Seek" }.then(gestures)) {
        val y = size.height / 2
        val stroke = 4.dp.toPx()
        drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), strokeWidth = stroke, cap = StrokeCap.Round)
        val px = size.width * fraction
        if (px > 0f) {
            drawLine(
                Brush.horizontalGradient(listOf(PlayedStart, PlayedEnd), startX = 0f, endX = px.coerceAtLeast(1f)),
                Offset(0f, y),
                Offset(px, y),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
        if (enabled) drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(px, y))
    }
}
