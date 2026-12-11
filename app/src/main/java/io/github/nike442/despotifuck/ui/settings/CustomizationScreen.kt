package io.github.nike442.despotifuck.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfText
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset
import io.github.nike442.despotifuck.ui.theme.PanelLook

/**
 * Settings → Customization (M7): Look (the bars frosted or solid), Background, Tabs (their order) and Sound.
 * Every change applies at once and is saved ([onChange] gets a change to the current settings).
 */
@Composable
fun CustomizationScreen(
    custom: Customization,
    onChange: ((Customization) -> Customization) -> Unit,
    onCustomColours: () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Customization", style = DsfText.PageHeading, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp))

        SectionHeading("Look")
        ChoiceRow("Frosted", "The mini-player and tab bar blur what's behind them", custom.look == PanelLook.FROSTED) {
            onChange { it.copy(look = PanelLook.FROSTED) }
        }
        ChoiceRow("Solid", "The mini-player and tab bar are solid plum", custom.look == PanelLook.SOLID) {
            onChange { it.copy(look = PanelLook.SOLID) }
        }

        SectionHeading("Background")

        SectionHeading("Tabs")

        SectionHeading("Sound")

        Spacer(Modifier.height(16.dp + LocalBottomInset.current))
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text.uppercase(),
        color = DsfColors.TextSecondary,
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 4.dp),
    )
}

@Composable
private fun ChoiceRow(title: String, subtitle: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = DsfText.RowTitle)
            Text(subtitle, style = DsfText.RowSubtitle)
        }
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = DsfColors.Accent, unselectedColor = DsfColors.TextSecondary),
        )
    }
}
