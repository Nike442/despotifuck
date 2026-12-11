package io.github.nike442.despotifuck.ui.settings

import androidx.compose.foundation.background
import io.github.nike442.despotifuck.ui.theme.FrostBehindWindow
import io.github.nike442.despotifuck.ui.theme.FrostSheetTint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import io.github.nike442.despotifuck.ui.theme.LocalBottomInset
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nike442.despotifuck.AppInfo
import io.github.nike442.despotifuck.spotify.Me
import io.github.nike442.despotifuck.ui.Cover
import io.github.nike442.despotifuck.ui.LoadState
import io.github.nike442.despotifuck.ui.theme.DsfColors
import io.github.nike442.despotifuck.ui.theme.DsfText

/**
 * Settings, the fourth tab: the account, Customization (M7), Log out (after a confirm), Debug, About. Spotify's web player has
 * no Autoplay setting (M4 recording), so there is no Autoplay row.
 */
@Composable
fun SettingsScreen(me: LoadState<Me>, onCustomize: () -> Unit, onLogOut: () -> Unit, onDebug: () -> Unit, version: String) {
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Settings", style = DsfText.PageHeading, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp))
        AccountRow(me)
        SettingRow(title = "Customization", subtitle = "Colours, tabs and sound", onClick = onCustomize)
        SettingRow(title = "Log out", subtitle = "Sign this app out of Spotify") { confirm = true }
        SettingRow(title = "Debug", subtitle = "The engine's log and tools", onClick = onDebug)
        SettingRow(title = AppInfo.LABEL, subtitle = "Version $version")
        Spacer(Modifier.height(LocalBottomInset.current))
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = {
                FrostBehindWindow()
                Text("Log out of Spotify?")
            },
            text = { Text("You'll need your password to log back in.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = false
                    onLogOut()
                }) { Text("Log out", color = DsfColors.Accent) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel", color = DsfColors.Text) } },
            containerColor = FrostSheetTint,
            titleContentColor = DsfColors.Text,
            textContentColor = DsfColors.TextSecondary,
        )
    }
}

@Composable
private fun AccountRow(me: LoadState<Me>) {
    val name = when (me) {
        LoadState.Loading -> "…"
        is LoadState.Failed -> "Couldn't load your account"
        is LoadState.Loaded -> me.value.name.ifBlank { me.value.userId }
    }
    val picture = (me as? LoadState.Loaded)?.value?.imageUrl
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val circle = Modifier.size(52.dp)
        if (picture != null) {
            Cover(picture, circle, CircleShape)
        } else {
            // Spotify draws the name's first letter when there is no picture
            Box(circle.clip(CircleShape).background(Color(0xFFE8115B)), contentAlignment = Alignment.Center) {
                Text(
                    if (me is LoadState.Loaded) name.take(1).uppercase() else "",
                    color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = DsfText.RowTitle, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Spotify account", style = DsfText.RowSubtitle)
        }
    }
}

@Composable
private fun SettingRow(title: String, subtitle: String, onClick: (() -> Unit)? = null) {
    val m = Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }
    Column(m.padding(horizontal = 16.dp, vertical = 14.dp)) {
        Text(title, style = DsfText.RowTitle)
        Text(subtitle, style = DsfText.RowSubtitle)
    }
}
