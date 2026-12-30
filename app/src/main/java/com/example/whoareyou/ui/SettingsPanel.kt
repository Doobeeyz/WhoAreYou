package com.example.whoareyou.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.example.whoareyou.R
import com.example.whoareyou.settings.VoiceoverSettings

@Composable
fun SettingsPanel(
    settings: VoiceoverSettings,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSpeakAuthorChange: (Boolean) -> Unit,
    onSpeakTextChange: (Boolean) -> Unit,
    onVoiceReplyChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = expanded) { onExpandedChange(false) }
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Column {
            PanelHeader(expanded, onClick = { onExpandedChange(!expanded) })
            AnimatedVisibility(visible = expanded) {
                Column(
                    Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 8.dp)
                ) {
                    SwitchRow("Озвучивать автора", settings.speakAuthor, onSpeakAuthorChange)
                    SwitchRow("Озвучивать текст", settings.speakText, onSpeakTextChange)
                    SwitchRow("Отвечать голосом", settings.voiceReply, onVoiceReplyChange)
                }
            }
        }
    }
}

@Composable
private fun PanelHeader(expanded: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val arrowRotation by animateFloatAsState(if (expanded) 180f else 0f, label = "arrow")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = if (expanded) "Развёрнуто" else "Свёрнуто" }
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_settings),
            contentDescription = null,
            tint = colors.onSurfaceVariant
        )
        Text(
            text = "Настройки",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 12.dp)
        )
        Icon(
            painter = painterResource(R.drawable.ic_expand_less),
            contentDescription = null,
            tint = colors.onSurfaceVariant,
            modifier = Modifier.rotate(arrowRotation)
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}
