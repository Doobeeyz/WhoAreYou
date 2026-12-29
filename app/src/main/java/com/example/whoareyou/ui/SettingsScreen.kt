package com.example.whoareyou.ui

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
import com.example.whoareyou.R
import com.example.whoareyou.settings.VoiceoverSettings
import com.example.whoareyou.settings.getVoiceoverSettingsFlow
import com.example.whoareyou.settings.setCallsEnabled
import com.example.whoareyou.settings.setNotificationsEnabled
import com.example.whoareyou.settings.setSpeakAuthor
import com.example.whoareyou.settings.setSpeakText
import com.example.whoareyou.ui.theme.WhoAreYouTheme
import kotlinx.coroutines.launch

private val MaxDiameter = 360.dp

/** Какие системные доступы уже выданы приложению. */
data class AccessState(
    val notificationAccess: Boolean = true,
    val bluetooth: Boolean = true,
    val phoneAndContacts: Boolean = true
)

@Composable
fun SettingsScreen(
    access: AccessState,
    onOpenNotificationAccess: () -> Unit,
    onOpenAppSettings: () -> Unit,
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
        onOpenNotificationAccess = onOpenNotificationAccess,
        onOpenAppSettings = onOpenAppSettings,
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
    onOpenNotificationAccess: () -> Unit,
    onOpenAppSettings: () -> Unit,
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
                    AccessHint(settings, access, onOpenNotificationAccess, onOpenAppSettings)
                }
                BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    VoiceoverToggles(
                        settings,
                        minOf(maxWidth, maxHeight, MaxDiameter),
                        onNotificationsChange, onCallsChange
                    )
                }
            }
        } else {
            // Круг стоит точно по центру экрана и не сдвигается, когда появляется подсказка
            val diameter = minOf(maxWidth, maxHeight - 240.dp, MaxDiameter)
            Header(Modifier.align(Alignment.TopCenter))
            Box(Modifier.align(Alignment.Center)) {
                VoiceoverToggles(
                    settings, diameter, onNotificationsChange, onCallsChange
                )
            }
            Box(Modifier.align(Alignment.BottomCenter)) {
                AccessHint(settings, access, onOpenNotificationAccess, onOpenAppSettings)
            }
        }
        if (settings != null) {
            SettingsMenu(
                settings, onSpeakAuthorChange, onSpeakTextChange,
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
    // Пока настройки читаются с диска, круг не рисуем, чтобы он не мигал чужим состоянием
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
            onCheckedChange = onNotificationsChange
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

/** Подсказка, если включённая озвучка не заработает без недостающего доступа. */
@Composable
private fun AccessHint(
    settings: VoiceoverSettings?,
    access: AccessState,
    onOpenNotificationAccess: () -> Unit,
    onOpenAppSettings: () -> Unit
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
    }
}

@Composable
private fun AccessCard(text: String, onClick: () -> Unit) {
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
            FilledTonalButton(onClick = onClick) { Text("Открыть") }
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
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
