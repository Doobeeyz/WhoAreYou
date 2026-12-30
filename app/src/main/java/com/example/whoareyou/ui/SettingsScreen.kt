package com.example.whoareyou.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.whoareyou.R
import com.example.whoareyou.settings.VoiceoverSettings
import com.example.whoareyou.settings.getVoiceoverSettingsFlow
import com.example.whoareyou.settings.setCallsEnabled
import com.example.whoareyou.settings.setNotificationsEnabled
import com.example.whoareyou.settings.setSpeakAuthor
import com.example.whoareyou.settings.setSpeakText
import com.example.whoareyou.settings.setVoiceReply
import com.example.whoareyou.ui.theme.IndigoGlow
import com.example.whoareyou.ui.theme.WhoAreYouTheme
import kotlinx.coroutines.launch

private val MaxDiameter = 360.dp

data class AccessState(
    val notificationAccess: Boolean = true,
    val bluetooth: Boolean = true,
    val phoneAndContacts: Boolean = true,
    val microphone: Boolean = true,
    val speechModel: Boolean = true
)

@Composable
fun SettingsScreen(
    access: AccessState,
    onOpenNotificationAccess: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDownloadSpeechModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by remember(context) { getVoiceoverSettingsFlow(context) }
        .collectAsState(initial = null)

    SettingsContent(
        settings = settings,
        access = access,
        onNotificationsChange = { scope.launch { setNotificationsEnabled(context, it) } },
        onCallsChange = { scope.launch { setCallsEnabled(context, it) } },
        onSpeakAuthorChange = { scope.launch { setSpeakAuthor(context, it) } },
        onSpeakTextChange = { scope.launch { setSpeakText(context, it) } },
        onVoiceReplyChange = { scope.launch { setVoiceReply(context, it) } },
        onOpenNotificationAccess = onOpenNotificationAccess,
        onOpenAppSettings = onOpenAppSettings,
        onDownloadSpeechModel = onDownloadSpeechModel,
        modifier = modifier
    )
}

@Composable
private fun SettingsContent(
    settings: VoiceoverSettings?,
    access: AccessState,
    onNotificationsChange: (Boolean) -> Unit,
    onCallsChange: (Boolean) -> Unit,
    onSpeakAuthorChange: (Boolean) -> Unit,
    onSpeakTextChange: (Boolean) -> Unit,
    onVoiceReplyChange: (Boolean) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDownloadSpeechModel: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier = modifier.padding(24.dp)) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(24.dp)
                ) {
                    Header()
                    AccessHint(settings, access, onOpenNotificationAccess, onOpenAppSettings, onDownloadSpeechModel)
                }
                // Свечение выходит за границы круга и не должно ложиться поверх текста
                BoxWithConstraints(Modifier.weight(1f).zIndex(-1f), contentAlignment = Alignment.Center) {
                    VoiceoverToggles(
                        settings,
                        minOf(maxWidth, maxHeight, MaxDiameter),
                        onNotificationsChange, onCallsChange
                    )
                }
            }
        } else {
            val diameter = minOf(maxWidth, maxHeight - 240.dp, MaxDiameter)
            Header(Modifier.align(Alignment.TopCenter))
            Box(Modifier.align(Alignment.Center).zIndex(-1f)) {
                VoiceoverToggles(
                    settings, diameter, onNotificationsChange, onCallsChange
                )
            }
            Box(Modifier.align(Alignment.BottomCenter)) {
                AccessHint(settings, access, onOpenNotificationAccess, onOpenAppSettings, onDownloadSpeechModel)
            }
        }
        if (settings != null) {
            SettingsMenu(
                settings, onSpeakAuthorChange, onSpeakTextChange, onVoiceReplyChange,
                Modifier.align(Alignment.TopEnd)
            )
        }
    }
}

@Composable
private fun Header(modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "WhoAreYou",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = "Что озвучивать в наушниках",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun VoiceoverToggles(
    settings: VoiceoverSettings?,
    diameter: Dp,
    onNotificationsChange: (Boolean) -> Unit,
    onCallsChange: (Boolean) -> Unit
) {
    if (settings == null) return
    val colors = MaterialTheme.colorScheme
    SplitCircleToggle(
        diameter = diameter,
        left = HalfToggle(
            label = "Уведомления",
            icon = R.drawable.ic_message,
            checked = settings.notifications,
            activeColor = colors.primary,
            onActiveColor = colors.onPrimary,
            onCheckedChange = onNotificationsChange,
            glowColor = if (isSystemInDarkTheme()) IndigoGlow else colors.primary
        ),
        right = HalfToggle(
            label = "Звонки",
            icon = R.drawable.ic_call,
            checked = settings.calls,
            activeColor = colors.tertiary,
            onActiveColor = colors.onTertiary,
            onCheckedChange = onCallsChange
        )
    )
}

@Composable
private fun AccessHint(
    settings: VoiceoverSettings?,
    access: AccessState,
    onOpenNotificationAccess: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onDownloadSpeechModel: () -> Unit
) {
    if (settings == null || !(settings.notifications || settings.calls)) return
    when {
        !access.notificationAccess -> AccessCard(
            "Без доступа к уведомлениям озвучка не работает", onOpenNotificationAccess
        )
        !access.bluetooth -> AccessCard(
            "Разрешите «Устройства поблизости», чтобы находить гарнитуру", onOpenAppSettings
        )
        settings.calls && !access.phoneAndContacts -> AccessCard(
            "Для звонков нужен доступ к телефону, журналу вызовов и контактам",
            onOpenAppSettings
        )
        settings.notifications && settings.voiceReply && !access.microphone -> AccessCard(
            "Для голосовых ответов нужен доступ к микрофону", onOpenAppSettings
        )
        settings.notifications && settings.voiceReply && !access.speechModel -> AccessCard(
            "Для голосовых ответов без интернета нужна русская модель распознавания",
            onDownloadSpeechModel,
            button = "Скачать"
        )
    }
}

@Composable
private fun AccessCard(text: String, onClick: () -> Unit, button: String = "Открыть") {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, top = 12.dp, end = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 12.dp)
            )
            FilledTonalButton(onClick = onClick) { Text(button) }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    WhoAreYouTheme {
        Box(Modifier.fillMaxSize()) {
            SettingsContent(
                settings = VoiceoverSettings(notifications = true, calls = false),
                access = AccessState(notificationAccess = false),
                onNotificationsChange = {},
                onCallsChange = {},
                onSpeakAuthorChange = {},
                onSpeakTextChange = {},
                onOpenNotificationAccess = {},
                onOpenAppSettings = {},
                onDownloadSpeechModel = {},
                onVoiceReplyChange = {},
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
