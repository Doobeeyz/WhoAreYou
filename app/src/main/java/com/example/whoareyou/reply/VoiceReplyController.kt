package com.example.whoareyou.reply

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.whoareyou.tts.Phrase
import com.example.whoareyou.tts.TtsManager

class VoiceReplyController(
    private val context: Context,
    private val ttsManager: TtsManager
) {
    private enum class State { IDLE, LISTENING, CONFIRM, RESUMING }

    private val handler = Handler(Looper.getMainLooper())
    private val audioManager = context.getSystemService(AudioManager::class.java)

    private var state = State.IDLE
    private var session = 0
    private var target: ReplyTarget? = null
    private var author = ""
    private var remaining = emptyList<Phrase>()
    private var recognizer: SpeechRecognizer? = null
    private var signal: ReplySignal? = null
    private var deviceListener: AudioManager.OnCommunicationDeviceChangedListener? = null

    val isActive: Boolean get() = state != State.IDLE

    fun onNextPressed(spoken: Phrase?, unread: List<Phrase>, severalChats: Boolean) {
        when (state) {
            State.IDLE -> if (spoken?.replyTarget != null) {
                target = spoken.replyTarget
                author = spoken.author
                remaining = unread
                start(sayName = severalChats)
            }
            State.CONFIRM -> start(sayName = false)
            State.LISTENING, State.RESUMING -> Unit
        }
    }

    fun cancelByPause(): Boolean {
        if (state == State.RESUMING) cancel()
        if (!isActive) return false
        Log.d(TAG, "cancelled by pause in $state, unread=${remaining.size}")
        val id = ++session
        handler.removeCallbacksAndMessages(null)
        state = State.RESUMING
        afterMicrophone(id) {
            playSignal(ReplySignal.Kind.CANCELLED, headset = false, id) { finish() }
        }
        return true
    }

    fun cancel() {
        if (!isActive) return
        Log.d(TAG, "cancelled in $state")
        remaining = emptyList()
        ttsManager.stopSpeaking()
        finish()
    }

    private fun start(sayName: Boolean) {
        val id = ++session
        handler.removeCallbacksAndMessages(null)
        ttsManager.hold()
        ttsManager.stopSpeaking()
        state = State.LISTENING
        val problem = findProblem()
        if (problem != null) {
            fail(problem)
            return
        }
        if (sayName) {
            say(author, id) { openMicrophone(id) }
        } else {
            // Через очередь: stopSpeaking() тоже выполняется через неё
            handler.post { if (id == session) openMicrophone(id) }
        }
    }

    private fun findProblem(): String? = when {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED -> "Нет доступа к микрофону"
        !VoiceReplyService.isRunning -> "Чтобы отвечать голосом, откройте приложение"
        !OfflineSpeech.isAvailable(context) -> "Распознавание речи без интернета недоступно"
        audioManager.mode != AudioManager.MODE_NORMAL -> "Во время звонка ответить нельзя"
        else -> null
    }

    private fun say(text: String, id: Int, next: () -> Unit) {
        // Движок TTS может потерять фразу и не вызвать колбэк
        val timeout = Runnable {
            if (id == session) {
                ttsManager.stopSpeaking()
                fail("Ответ не отправлен")
            }
        }
        handler.postDelayed(timeout, SAY_TIMEOUT_MS + text.length * SAY_TIMEOUT_PER_CHAR_MS)
        ttsManager.speak(listOf(Phrase(text) { success ->
            if (id == session) {
                handler.removeCallbacks(timeout)
                if (success) next() else fail("Ответ не отправлен")
            }
        }))
    }

    // Микрофон гарнитуры доступен только через канал связи
    private fun openMicrophone(id: Int) {
        val device = audioManager.availableCommunicationDevices.firstOrNull {
            it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
        }
        if (device == null) {
            Log.d(TAG, "no headset microphone, using the default one")
            signalAndListen(id, headset = false)
            return
        }
        var started = false
        val startOnce = {
            if (!started && id == session) {
                started = true
                signalAndListen(id, headset = true)
            }
        }
        deviceListener = AudioManager.OnCommunicationDeviceChangedListener { current ->
            Log.d(TAG, "communication device: ${current?.type}")
            if (current?.id == device.id) startOnce()
        }.also { audioManager.addOnCommunicationDeviceChangedListener(context.mainExecutor, it) }
        val accepted = audioManager.setCommunicationDevice(device)
        Log.d(TAG, "headset microphone requested: $accepted")
        handler.postDelayed(startOnce, if (accepted) HEADSET_MIC_TIMEOUT_MS else 0L)
    }

    private fun signalAndListen(id: Int, headset: Boolean) {
        playSignal(ReplySignal.Kind.SPEAK, headset, id) { listen(id) }
    }

    private fun playSignal(kind: ReplySignal.Kind, headset: Boolean, id: Int, next: () -> Unit) {
        val signal = ReplySignal(kind, headset)
        this.signal = signal
        try {
            signal.play()
            Log.d(TAG, "signal $kind, headset=$headset")
        } catch (e: RuntimeException) {
            Log.e(TAG, "signal failed", e)
        }
        handler.postDelayed({ if (id == session) next() }, signal.durationMs)
    }

    private fun listen(id: Int) {
        try {
            recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).apply {
                setRecognitionListener(Listener(id))
                startListening(OfflineSpeech.recognizerIntent())
            }
        } catch (e: UnsupportedOperationException) {
            Log.e(TAG, "on-device recognition is unavailable", e)
            fail("Распознавание речи без интернета недоступно")
            return
        }
        Log.d(TAG, "listening")
        handler.postDelayed({ if (id == session) fail("Ответ не распознан") }, LISTEN_TIMEOUT_MS)
    }

    private fun confirm(text: String, id: Int) {
        handler.removeCallbacksAndMessages(null)
        state = State.CONFIRM
        afterMicrophone(id) {
            say("Ответ для $author: $text", id) {
                handler.postDelayed({ if (id == session) send(text) }, CANCEL_WINDOW_MS)
            }
        }
    }

    private fun send(text: String) {
        val target = target ?: return
        try {
            target.send(context, text)
            Log.d(TAG, "reply handed over to the messenger")
            finish()
        } catch (e: Exception) {
            Log.e(TAG, "reply failed", e)
            fail("Не удалось отправить ответ")
        }
    }

    private fun fail(message: String) {
        Log.d(TAG, "failed: $message")
        val id = ++session
        handler.removeCallbacksAndMessages(null)
        afterMicrophone(id) {
            ttsManager.speak(listOf(Phrase(message)))
            finish()
        }
    }

    private fun finish() {
        session++
        handler.removeCallbacksAndMessages(null)
        closeMicrophone()
        state = State.IDLE
        target = null
        if (remaining.isNotEmpty()) ttsManager.speak(remaining)
        remaining = emptyList()
        ttsManager.endHold()
    }

    // Гарнитура не сразу возвращается из режима связи и съедает начало фразы
    private fun afterMicrophone(id: Int, block: () -> Unit) {
        val usedHeadset = closeMicrophone()
        handler.postDelayed({ if (id == session) block() }, if (usedHeadset) HEADSET_RETURN_MS else 0L)
    }

    private fun closeMicrophone(): Boolean {
        signal?.stop()
        signal = null
        recognizer?.destroy()
        recognizer = null
        val listener = deviceListener ?: return false
        audioManager.removeOnCommunicationDeviceChangedListener(listener)
        audioManager.clearCommunicationDevice()
        deviceListener = null
        return true
    }

    private inner class Listener(private val id: Int) : RecognitionListener {
        override fun onResults(results: Bundle?) {
            if (id != session) return
            val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.firstOrNull()?.trim()
            if (text.isNullOrEmpty()) fail("Ответ не распознан") else confirm(text, id)
        }

        override fun onError(error: Int) {
            if (id != session) return
            Log.d(TAG, "recognition error $error")
            fail(
                when (error) {
                    SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
                    SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                        "Русский язык для распознавания без интернета не установлен"
                    SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Нет доступа к микрофону"
                    else -> "Ответ не распознан"
                }
            )
        }

        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    private companion object {
        const val TAG = "VOICE_REPLY"
        const val SAY_TIMEOUT_MS = 10_000L
        const val SAY_TIMEOUT_PER_CHAR_MS = 200L
        const val HEADSET_MIC_TIMEOUT_MS = 2_500L
        const val HEADSET_RETURN_MS = 700L
        const val LISTEN_TIMEOUT_MS = 30_000L
        const val CANCEL_WINDOW_MS = 3_000L
    }
}
