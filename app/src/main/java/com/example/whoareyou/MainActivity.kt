package com.example.whoareyou

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.whoareyou.reply.OfflineSpeech
import com.example.whoareyou.reply.VoiceReplyService
import com.example.whoareyou.service.MessengerNotificationListenerService
import com.example.whoareyou.settings.getVoiceoverSettingsFlow
import com.example.whoareyou.ui.AccessState
import com.example.whoareyou.ui.SettingsScreen
import com.example.whoareyou.ui.theme.WhoAreYouTheme
import kotlinx.coroutines.launch

private val PHONE_PERMISSIONS = listOf(
    Manifest.permission.READ_PHONE_STATE,
    Manifest.permission.READ_CALL_LOG,
    Manifest.permission.READ_CONTACTS
)

class MainActivity : ComponentActivity() {

    private var access by mutableStateOf(AccessState())

    private val permissionsLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            Log.d("NOTIF_LISTENER", "permissions: $result")
            access = readAccessState()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestMissingPermissions()
        keepVoiceReplyServiceInSync()
        setContent {
            WhoAreYouTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    SettingsScreen(
                        access = access,
                        onOpenNotificationAccess = {
                            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                        },
                        onOpenAppSettings = {
                            startActivity(
                                Intent(
                                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                    Uri.fromParts("package", packageName, null)
                                )
                            )
                        },
                        onDownloadSpeechModel = {
                            OfflineSpeech.requestModelDownload(this)
                        },
                        modifier = Modifier.padding(innerPadding).fillMaxSize()
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        access = readAccessState()
        rebindNotificationListenerIfAllowed()
        OfflineSpeech.checkModelMissing(this) { missing ->
            access = access.copy(speechModel = !missing)
        }
    }

    // Сервис с микрофоном можно запустить, только пока приложение на экране
    private fun keepVoiceReplyServiceInSync() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                getVoiceoverSettingsFlow(this@MainActivity).collect { settings ->
                    VoiceReplyService.sync(
                        this@MainActivity,
                        enabled = settings.notifications && settings.voiceReply &&
                                isGranted(Manifest.permission.RECORD_AUDIO)
                    )
                }
            }
        }
    }

    private fun isGranted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

    private fun readAccessState() = AccessState(
        notificationAccess = NotificationManagerCompat.getEnabledListenerPackages(this)
            .contains(packageName),
        bluetooth = isGranted(Manifest.permission.BLUETOOTH_CONNECT),
        phoneAndContacts = PHONE_PERMISSIONS.all(::isGranted),
        microphone = isGranted(Manifest.permission.RECORD_AUDIO),
        speechModel = access.speechModel
    )

    private fun requestMissingPermissions() {
        val missing = (PHONE_PERMISSIONS + Manifest.permission.BLUETOOTH_CONNECT + Manifest.permission.RECORD_AUDIO)
            .filterNot(::isGranted)
        if (missing.isNotEmpty()) {
            permissionsLauncher.launch(missing.toTypedArray())
        }
    }

    private fun rebindNotificationListenerIfAllowed() {
        Log.d("NOTIF_LISTENER", "notification access enabled = ${access.notificationAccess}")
        if (access.notificationAccess) {
            NotificationListenerService.requestRebind(
                ComponentName(this, MessengerNotificationListenerService::class.java)
            )
        }
    }
}
