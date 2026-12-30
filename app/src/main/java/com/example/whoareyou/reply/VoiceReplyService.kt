package com.example.whoareyou.reply

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import com.example.whoareyou.MainActivity
import com.example.whoareyou.R

class VoiceReplyService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(
                NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
            isRunning = true
        } catch (e: RuntimeException) {
            Log.e("VOICE_REPLY", "cannot start microphone service", e)
            stopSelf()
        }
        // Из фона система не даст перезапустить сервис с микрофоном
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Голосовые ответы", NotificationManager.IMPORTANCE_LOW)
        )
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_message)
            .setContentTitle("Голосовые ответы включены")
            .setContentText("Микрофон включается только на время ответа")
            .setContentIntent(openApp)
            .setOngoing(true)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "voice_reply"
        private const val NOTIFICATION_ID = 1

        var isRunning = false
            private set

        fun sync(context: Context, enabled: Boolean) {
            val intent = Intent(context, VoiceReplyService::class.java)
            if (enabled) {
                if (!isRunning) context.startForegroundService(intent)
            } else {
                context.stopService(intent)
            }
        }
    }
}
