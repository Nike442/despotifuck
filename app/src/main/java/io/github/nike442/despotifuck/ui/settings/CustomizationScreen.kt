package io.github.nike442.despotifuck.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.IconButton
import io.github.nike442.despotifuck.ui.nav.Tab
import io.github.nike442.despotifuck.ui.nav.icon
import io.github.nike442.despotifuck.ui.nav.label
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import io.github.nike442.despotifuck.ui.theme.Gradients
import io.github.nike442.despotifuck.ui.theme.Wash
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
        SwitchRow("Colours from the song", "The background follows the playing song's cover", custom.songColours) { on ->
            onChange { it.copy(songColours = on) }
        }
        if (!custom.songColours) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Gradients.presets.forEach { p ->
                    GradientTile(p.name, p.wash, selected = custom.gradient == p.id) { onChange { it.copy(gradient = p.id) } }
                }
                GradientTile("Custom", customWash(custom), selected = custom.gradient == CUSTOM_GRADIENT, edit = true) {
                    onChange { it.copy(gradient = CUSTOM_GRADIENT) }
                    onCustomColours()
                }
            }
        }

        SectionHeading("Tabs")
        Text("The first tab is where the app opens.", style = DsfText.RowSubtitle, modifier = Modifier.padding(horizontal = 16.dp))
        custom.tabs.forEachIndexed { i, tab ->
            TabOrderRow(i + 1, tab, canUp = i > 0, canDown = i < custom.tabs.lastIndex,
                onUp = { onChange { it.moveTab(tab, -1) } }, onDown = { onChange { it.moveTab(tab, +1) } })
        }

        SectionHeading("Sound")
        SwitchRow("Pause at zero volume", "Turning it up within 5 minutes plays again", custom.pauseAtZero) { on ->
            onChange { it.copy(pauseAtZero = on) }
        }
        SwitchRow("Pause when headphones disconnect", "Stays paused when they reconnect", custom.pauseOnDisconnect) { on ->
            onChange { it.copy(pauseOnDisconnect = on) }
        }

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
internal fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = DsfText.RowTitle)
            Text(subtitle, style = DsfText.RowSubtitle)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = DsfColors.Accent,
                uncheckedThumbColor = DsfColors.TextSecondary,
                uncheckedTrackColor = DsfColors.Card,
                uncheckedBorderColor = DsfColors.TextSecondary,
            ),
        )
    }
}

/** One tab in the order, with its place number and up / down arrows. */
@Composable
private fun TabOrderRow(place: Int, tab: Tab, canUp: Boolean, canDown: Boolean, onUp: () -> Unit, onDown: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$place", style = DsfText.RowSubtitle, modifier = Modifier.width(20.dp))
        Icon(tab.icon, contentDescription = null, tint = DsfColors.TextSecondary)
        Text(tab.label, style = DsfText.RowTitle, modifier = Modifier.weight(1f).padding(start = 12.dp))
        IconButton(onClick = onUp, enabled = canUp) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Move ${tab.label} up", tint = DsfColors.Text.copy(alpha = if (canUp) 1f else 0.25f))
        }
        IconButton(onClick = onDown, enabled = canDown) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Move ${tab.label} down", tint = DsfColors.Text.copy(alpha = if (canDown) 1f else 0.25f))
        }
    }
}

/** A gradient to pick: its two colours, its name under it, ringed when chosen ([edit]: the Custom tile). */
@Composable
private fun GradientTile(name: String, wash: Wash, selected: Boolean, edit: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Column(Modifier.width(64.dp).clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(56.dp).background(Brush.verticalGradient(listOf(Color(wash.top), Color(wash.mid))), shape)
                .border(if (selected) 3.dp else 1.dp, if (selected) DsfColors.Accent else Color.White.copy(alpha = 0.2f), shape),
            contentAlignment = Alignment.Center,
        ) {
            if (edit) Icon(Icons.Filled.Edit, contentDescription = null, tint = Color.White.copy(alpha = 0.85f))
        }
        Text(
            name,
            fontSize = 12.sp,
            color = if (selected) DsfColors.Text else DsfColors.TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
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
