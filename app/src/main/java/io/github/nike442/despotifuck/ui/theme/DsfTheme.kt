package io.github.nike442.despotifuck.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object DsfColors {
    val Background = Color(0xFF0D0A0F)
    val GradientTop = Color(0xFF5A1F33)
    val GradientMid = Color(0xFF2E1A47)
    val Card = Color(0xFF1C1720)
    val Accent = Color(0xFF4F8CFF)
    val Text = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFA9A3B0)
}

object DsfText {
    val PageHeading = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = DsfColors.Text)
    val SectionHeading = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.Bold, color = DsfColors.Text)
    val RowTitle = TextStyle(fontSize = 16.sp, color = DsfColors.Text)
    val RowSubtitle = TextStyle(fontSize = 13.sp, color = DsfColors.TextSecondary)
}

object DsfShapes {
    val Card = RoundedCornerShape(16.dp)
    val Pill = RoundedCornerShape(28.dp)
}

/** The colour wash behind the top of every screen: plum → violet → background over [GradientHeight]. */
val GradientHeight = 320.dp
val TopGradient = Brush.verticalGradient(listOf(DsfColors.GradientTop, DsfColors.GradientMid, DsfColors.Background))

@Composable
fun DsfTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = DsfColors.Accent,
            onPrimary = DsfColors.Text,
            background = DsfColors.Background,
            onBackground = DsfColors.Text,
            surface = DsfColors.Background,
            onSurface = DsfColors.Text,
            surfaceVariant = DsfColors.Card,
            onSurfaceVariant = DsfColors.TextSecondary,
        ),
        content = content,
    )
}
