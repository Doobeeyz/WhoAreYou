package com.example.whoareyou.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.Notification.MessagingStyle.Message.getMessagesFromBundleArray
import android.app.Person
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.core.os.BundleCompat
import com.example.whoareyou.call.IncomingCallAnnouncer
import com.example.whoareyou.reply.ReplyTarget
import com.example.whoareyou.reply.VoiceReplyController
import com.example.whoareyou.settings.VoiceoverSettings
import com.example.whoareyou.settings.getVoiceoverSettingsFlow
import com.example.whoareyou.tts.Phrase
import com.example.whoareyou.tts.TtsManager
import com.example.whoareyou.util.AuthorLabels
import com.example.whoareyou.util.BluetoothHeadsetChecker
import com.example.whoareyou.util.MessagePhrase
import com.example.whoareyou.util.TextCleaner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class MessengerNotificationListenerService : NotificationListenerService(){

    private val allowedPackages = mapOf("com.whatsapp" to "WhatsApp", "org.telegram.messenger" to "Telegram")
    private val authorLabels = AuthorLabels()
    private val spokenMessages = mutableSetOf<Pair<Long, String>>()

    private lateinit var ttsManager: TtsManager
    private lateinit var bluetoothHeadsetChecker: BluetoothHeadsetChecker
    private lateinit var powerManager: PowerManager
    private lateinit var incomingCallAnnouncer: IncomingCallAnnouncer
    private lateinit var voiceReply: VoiceReplyController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // До загрузки настроек молчим, чтобы не озвучить то, что пользователь отключил
    private var settings = VoiceoverSettings(notifications = false, calls = false, voiceReply = false)

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var pendingRunnable: Runnable? = null
    private val pendingMessages = mutableListOf<IncomingMessage>()

    private val headsetLostReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Log.d("NOTIF_LISTENER", "headset lost, stop speaking")
            clearPending()
            voiceReply.cancel()
            ttsManager.stopSpeaking()
        }
    }

    private class IncomingMessage(
        val time: Long,
        val messenger: String,
        val chat: String,
        val author: String,
        val text: String,
        val replyTarget: ReplyTarget?
    )

    @SuppressLint("MissingPermission")
    override fun onCreate() {
        super.onCreate()
        bluetoothHeadsetChecker = BluetoothHeadsetChecker(this)
        ttsManager = TtsManager(this, canSpeak = bluetoothHeadsetChecker::isHeadsetConnected)
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        voiceReply = VoiceReplyController(this, ttsManager)
        incomingCallAnnouncer = IncomingCallAnnouncer(
            this,
            ttsManager,
            bluetoothHeadsetChecker,
            isEnabled = { settings.calls },
            onRingingStarted = { voiceReply.cancel() }
        )
        incomingCallAnnouncer.start()
        ContextCompat.registerReceiver(
            this,
            headsetLostReceiver,
            IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        ttsManager.onInterrupted = {
            if (!voiceReply.cancelByPause()) clearPending()
        }
        ttsManager.onNextTrack = voiceReply::onNextPressed
        scope.launch {
            getVoiceoverSettingsFlow(this@MessengerNotificationListenerService).collect(::applySettings)
        }
    }

    private fun applySettings(new: VoiceoverSettings) {
        val old = settings
        settings = new
        val notificationsOff = old.notifications && !new.notifications
        val stopSpeech = notificationsOff ||
                (old.calls && !new.calls) ||
                (old.speakText && !new.speakText)
        if (notificationsOff) clearPending()
        if (stopSpeech || (old.voiceReply && !new.voiceReply)) voiceReply.cancel()
        if (stopSpeech) ttsManager.stopSpeaking()
    }

    private fun clearPending() {
        pendingRunnable?.let { handler.removeCallbacks(it) }
        pendingRunnable = null
        pendingMessages.clear()
    }

    override fun onDestroy() {
        scope.cancel()
        unregisterReceiver(headsetLostReceiver)
        handler.removeCallbacksAndMessages(null)
        incomingCallAnnouncer.stop()
        voiceReply.cancel()
        ttsManager.release()
        super.onDestroy()
    }

    private fun scheduleSpeak(){
        pendingRunnable?.let { handler.removeCallbacks(it)}
        val runnable = Runnable{
            if (voiceReply.isActive) {
                scheduleSpeak()
                return@Runnable
            }
            val phrases = MessagePhrase.splitByChat(pendingMessages.sortedBy { it.time }) { it.chat }
                .map { messages ->
                    val last = messages.last()
                    val author = authorLabels.label(last.author, last.messenger, last.chat)
                    Phrase(
                        MessagePhrase.build(
                            messages.map { Triple(it.time, author, it.text) },
                            settings.speakAuthor,
                            settings.speakText
                        ),
                        last.replyTarget,
                        last.chat,
                        author
                    )
                }
            if (phrases.isNotEmpty()){
                ttsManager.speak(phrases)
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

    private fun isOwnMessage(
        msg: Notification.MessagingStyle.Message,
        user: Person?,
        chatTitle: String?
    ): Boolean {
        // По документации MessagingStyle пустой отправитель — сам пользователь
        val sender = msg.senderPerson ?: return true
        if (user == null) return false
        if (sender.key != null && user.key != null) return sender.key == user.key
        val name = sender.name?.toString()
        return name == user.name?.toString() && name != chatTitle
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
        // Сводка группы, которую создаёт сам Android
        if (isSummary && messagesArray == null && title == null) return

        val author = title ?: "неизвестно"
        val messenger = allowedPackages.getValue(sbn.packageName)
        val replyTarget = if (settings.voiceReply) {
            ReplyTarget.from(sbn)
        } else null

        if (messagesArray != null){
            val user = sbn.notification?.extras?.let {
                BundleCompat.getParcelable(it, Notification.EXTRA_MESSAGING_PERSON, Person::class.java)
            }
            val chat = "$messenger|${sbn.notification?.shortcutId ?: sbn.key}"
            for (msg in getMessagesFromBundleArray(messagesArray)){
                val key = Pair(msg.timestamp, msg.text.toString())
                if (!spokenMessages.contains(key)){
                    Log.d("NOTIF_LISTENER", "${sbn.packageName} | $title | ${msg.text}")
                    spokenMessages.add(key)
                    if (isOwnMessage(msg, user, title)) continue
                    authorLabels.remember(author, messenger, chat)
                    pendingMessages.add(
                        IncomingMessage(
                            msg.timestamp,
                            messenger,
                            chat,
                            author,
                            TextCleaner.cleanText(msg.text.toString()),
                            replyTarget
                        )
                    )
                }
            }
            if (pendingMessages.isNotEmpty()){
                scheduleSpeak()
            }
        } else {
            Log.d("NOTIF_LISTENER", sbn.packageName)
            Log.d("NOTIF_LISTENER", title ?: "")
            Log.d("NOTIF_LISTENER", "text: $currentText")

            authorLabels.remember(author, messenger, chat = null)
            pendingMessages.add(
                IncomingMessage(
                    sbn.postTime,
                    messenger,
                    "$messenger|$author",
                    author,
                    TextCleaner.cleanText(currentText ?: ""),
                    replyTarget
                )
            )

            scheduleSpeak()
        }
    }
}