package com.example.whoareyou.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.Notification.MessagingStyle.Message.getMessagesFromBundleArray
import android.content.Context
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.whoareyou.call.IncomingCallAnnouncer
import com.example.whoareyou.settings.VoiceoverSettings
import com.example.whoareyou.settings.getVoiceoverSettingsFlow
import com.example.whoareyou.tts.TtsManager
import com.example.whoareyou.util.BluetoothHeadsetChecker
import com.example.whoareyou.util.MessagePhrase
import com.example.whoareyou.util.TextCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MessengerNotificationListenerService : NotificationListenerService(){

    private val allowedPackages = setOf("com.whatsapp", "org.telegram.messenger")
    private val spokenMessages = mutableSetOf<Pair<Long, String>>()

    private lateinit var ttsManager: TtsManager
    private lateinit var bluetoothHeadsetChecker: BluetoothHeadsetChecker
    private lateinit var powerManager: PowerManager
    private lateinit var incomingCallAnnouncer: IncomingCallAnnouncer

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // До загрузки настроек молчим, чтобы не озвучить то, что пользователь отключил
    private var settings = VoiceoverSettings(notifications = false, calls = false)

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null
    private val pendingMessages = mutableListOf<Triple<Long, String, String>>()

    override fun onCreate() {
        super.onCreate()
        ttsManager = TtsManager(this)
        bluetoothHeadsetChecker = BluetoothHeadsetChecker(this)
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        incomingCallAnnouncer = IncomingCallAnnouncer(this, ttsManager, bluetoothHeadsetChecker) { settings.calls }
        incomingCallAnnouncer.start()

        ttsManager.onInterrupted = { clearPending() }
        scope.launch {
            getVoiceoverSettingsFlow(this@MessengerNotificationListenerService).collect(::applySettings)
        }
    }

    private fun applySettings(new: VoiceoverSettings) {
        val old = settings
        settings = new
        if (old.notifications && !new.notifications) clearPending()
        if ((old.notifications && !new.notifications) ||
            (old.calls && !new.calls) ||
            (old.speakText && !new.speakText)
        ) {
            ttsManager.stopSpeaking()
        }
    }

    private fun clearPending() {
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = null
        pendingMessages.clear()
    }

    override fun onDestroy() {
        scope.cancel()
        handler.removeCallbacksAndMessages(null)
        incomingCallAnnouncer.stop()
        ttsManager.release()
        super.onDestroy()
    }

    private fun scheduleSpeak(){
        pendingRunnable?.let { handler.removeCallbacks(it)}
        val runnable = Runnable{
            val phrase = MessagePhrase.build(pendingMessages, settings.speakAuthor, settings.speakText)
            if (phrase.isNotEmpty()){
                ttsManager.speak(phrase)
            }
            pendingMessages.clear()

        }
        pendingRunnable = runnable
        handler.postDelayed(runnable, 800L)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Log.d("NOTIF_LISTENER", "listener connected")
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        Log.d("NOTIF_LISTENER", "listener disconnected")
    }

    // Уведомление содержит и прошлые сообщения чата. Запоминаем пришедшие при выключенной
    // озвучке, чтобы после включения они не прозвучали все разом.
    private fun markAsSpoken(sbn: StatusBarNotification) {
        @Suppress("DEPRECATION")
        val messages = sbn.notification?.extras?.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return
        for (msg in getMessagesFromBundleArray(messages)) {
            spokenMessages.add(Pair(msg.timestamp, msg.text.toString()))
        }
    }

    @SuppressLint("MissingPermission")
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        Log.d("NOTIF_LISTENER", "posted: ${sbn?.packageName}")
        if (sbn == null) return
        if (sbn.packageName !in allowedPackages) return
        if (!settings.notifications) {
            Log.d("NOTIF_LISTENER", "skip: notifications voiceover is off")
            markAsSpoken(sbn)
            return
        }
        if (powerManager.isInteractive) {
            Log.d("NOTIF_LISTENER", "skip: screen is on")
            return
        }
        if (!bluetoothHeadsetChecker.isHeadsetConnected()) {
            Log.d("NOTIF_LISTENER", "skip: no headset or no BLUETOOTH_CONNECT permission")
            return
        }

        val messagesArray = sbn.notification?.extras?.getParcelableArray(Notification.EXTRA_MESSAGES)

        //провверка для приколов с повторной озвучкой увеломдений
        val isSummary = ((sbn.notification?.flags ?: 0) and Notification.FLAG_GROUP_SUMMARY) != 0
        Log.d(
            "NOTIF_DEBUG",
            "package_name=${sbn.packageName}, key=${sbn.key}, id=${sbn.id}, post_time=${sbn.postTime} is_summary=$isSummary, msg_count=${messagesArray?.size ?: -1}"
        )
        if(messagesArray != null) {
            for(msg in getMessagesFromBundleArray(messagesArray)){
                Log.d(
                    "NOTIF_DEBUG",
                    "msg ts = ${msg.timestamp}, msg text = ${msg.text}"
                )
            }
        }

        val progressMax = sbn.notification?.extras?.getInt(Notification.EXTRA_PROGRESS_MAX, -1) ?: -1
        if (progressMax > 0) return

        val title = sbn.notification?.extras?.getString(Notification.EXTRA_TITLE)
        val currentText = sbn.notification?.extras?.getString(Notification.EXTRA_TEXT)

        if (messagesArray != null){
            for (msg in getMessagesFromBundleArray(messagesArray)){
                val key = Pair(msg.timestamp, msg.text.toString())
                if (!spokenMessages.contains(key)){
                    Log.d("NOTIF_LISTENER", "${sbn.packageName} | $title | ${msg.text}")
                    spokenMessages.add(key)
                    pendingMessages.add(Triple(msg.timestamp, title?: "неизвестно", TextCleaner.cleanText(msg.text.toString())))
                }
            }
            if (pendingMessages.isNotEmpty()){
                scheduleSpeak()
            }
        } else {
            Log.d("NOTIF_LISTENER", sbn.packageName)
            Log.d("NOTIF_LISTENER", title ?: "")
            Log.d("NOTIF_LISTENER", "text: $currentText")

            pendingMessages.add(Triple(sbn.postTime, title ?: "неизвестно", TextCleaner.cleanText(currentText ?: "")))

            scheduleSpeak()
        }
    }
}