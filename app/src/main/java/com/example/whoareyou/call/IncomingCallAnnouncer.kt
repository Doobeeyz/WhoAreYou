package com.example.whoareyou.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyManager
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.whoareyou.tts.TtsManager
import com.example.whoareyou.util.BluetoothHeadsetChecker
import com.example.whoareyou.util.ContactLookup
import com.example.whoareyou.util.TextCleaner
import java.util.concurrent.Executors

class IncomingCallAnnouncer(
    private val context: Context,
    private val ttsManager: TtsManager,
    private val headsetChecker: BluetoothHeadsetChecker,
    private val isEnabled: () -> Boolean,
    private val onRingingStarted: () -> Unit
) {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var inCall = false
    private var announced = false
    private var callId = 0

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
            when (intent.getStringExtra(TelephonyManager.EXTRA_STATE)) {
                TelephonyManager.EXTRA_STATE_RINGING -> onRinging(intent)
                TelephonyManager.EXTRA_STATE_OFFHOOK -> onRingingEnded(inCall = true)
                TelephonyManager.EXTRA_STATE_IDLE -> onRingingEnded(inCall = false)
            }
        }
    }

    fun start() {
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED),
            ContextCompat.RECEIVER_EXPORTED
        )
    }

    fun stop() {
        context.unregisterReceiver(receiver)
        callId++
        executor.shutdown()
    }

    @SuppressLint("MissingPermission")
    private fun onRinging(intent: Intent) {
        onRingingStarted()
        // RINGING приходит дважды, номер есть только во втором; у скрытого номера поле пустое
        @Suppress("DEPRECATION")
        val numberKey = TelephonyManager.EXTRA_INCOMING_NUMBER
        if (!intent.hasExtra(numberKey)) return
        if (announced) return
        if (!isEnabled()) {
            Log.d(TAG, "skip: calls voiceover is off")
            return
        }
        if (inCall) {
            Log.d(TAG, "skip: call waiting during another call")
            return
        }
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            Log.d(TAG, "skip: no READ_CONTACTS permission")
            return
        }
        if (!headsetChecker.isHeadsetConnected()) {
            Log.d(TAG, "skip: no headset or no BLUETOOTH_CONNECT permission")
            return
        }

        announced = true
        val id = callId
        val number = intent.getStringExtra(numberKey)
        executor.execute {
            val phrase = try {
                val name = number?.takeIf { it.isNotBlank() }
                    ?.let { ContactLookup.findName(context, it) }
                if (name == null) UNKNOWN_NUMBER
                else TextCleaner.cleanText(name).ifEmpty { name }
            } catch (e: Exception) {
                Log.e(TAG, "contact lookup failed", e)
                return@execute
            }
            mainHandler.post {
                if (id != callId) return@post
                ttsManager.stopSpeaking()
                ttsManager.speak(phrase)
            }
        }
    }

    private fun onRingingEnded(inCall: Boolean) {
        this.inCall = inCall
        callId++
        if (announced) {
            announced = false
            ttsManager.stopSpeaking()
        }
    }

    private companion object {
        const val TAG = "CALL_ANNOUNCER"
        const val UNKNOWN_NUMBER = "неизвестный номер"
    }
}
