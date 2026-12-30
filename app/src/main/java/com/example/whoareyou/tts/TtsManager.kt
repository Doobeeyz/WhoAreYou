package com.example.whoareyou.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import android.view.KeyEvent
import com.example.whoareyou.reply.ReplyTarget

class Phrase(
    val text: String,
    val replyTarget: ReplyTarget? = null,
    val chat: String? = null,
    val author: String = "",
    val onFinished: ((success: Boolean) -> Unit)? = null
)

class TtsManager(
    context: Context,
    private val canSpeak: () -> Boolean
) : TextToSpeech.OnInitListener {

    private var tts: TextToSpeech? = null
    private var isInitialized = false
    private val pendingQueue = mutableListOf<Phrase>()
    private var focusRequest: AudioFocusRequest? = null
    private val audioManager: AudioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val activeUtterances = linkedMapOf<String, Phrase>()
    private var currentId: String? = null
    private var currentPhrase: Phrase? = null
    private val sessionChats = mutableSetOf<String>()
    private var sessionActive = false
    private var held = false
    private val closeReplyWindow = Runnable { finishSpeaking() }
    private var utteranceCounter = 0
    var onInterrupted: (() -> Unit)? = null
    var onNextTrack: ((current: Phrase?, unread: List<Phrase>, severalChats: Boolean) -> Unit)? = null

    private val mediaSession = MediaSession(context, "WhoAreYouTts").apply {
        setCallback(object : MediaSession.Callback() {
            // Одна кнопка play/pause может прийти любым из этих кодов
            override fun onMediaButtonEvent(mediaButtonIntent: android.content.Intent): Boolean {
                val event = androidx.core.content.IntentCompat.getParcelableExtra(
                    mediaButtonIntent, android.content.Intent.EXTRA_KEY_EVENT, KeyEvent::class.java
                )
                Log.d("TTS_MANAGER", "media button: ${event?.let { KeyEvent.keyCodeToString(it.keyCode) }} action=${event?.action}")
                if (event?.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    when (event.keyCode) {
                        KeyEvent.KEYCODE_MEDIA_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_PLAY,
                        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
                        KeyEvent.KEYCODE_MEDIA_STOP,
                        KeyEvent.KEYCODE_HEADSETHOOK -> interruptFromHeadset()
                        KeyEvent.KEYCODE_MEDIA_NEXT -> nextFromHeadset()
                    }
                }
                return true
            }
            override fun onPause() = interruptFromHeadset()
            override fun onStop() = interruptFromHeadset()
            override fun onPlay() = interruptFromHeadset()
            override fun onSkipToNext() = nextFromHeadset()
        }, mainHandler)
    }

    override fun onInit(status: Int) {
        mainHandler.post {
            if (status == TextToSpeech.SUCCESS) {
                Log.d("TTS_MANAGER", "TTS initialized")
                isInitialized = true
                if (pendingQueue.isNotEmpty()) speaker(pendingQueue.toList())
                pendingQueue.clear()
            } else {
                Log.d("TTS_MANAGER", "TTS initialization failed")
            }
        }
    }

    init {
        tts = TextToSpeech(context, this)
        focusRequest = buildFocusRequest()

        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                mainHandler.post {
                    val phrase = activeUtterances[utteranceId] ?: return@post
                    currentId = utteranceId
                    currentPhrase = phrase
                }
            }

            override fun onDone(utteranceId: String?) {
                mainHandler.post { onUtteranceFinished(utteranceId, success = true) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { onUtteranceFinished(utteranceId, success = false) }
            }

            // Приходит после tts.stop() для прерванных фраз onDone не вызывается
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                mainHandler.post { onUtteranceFinished(utteranceId, success = false) }
            }
        })
    }

    fun speak(text: String) = speak(listOf(Phrase(text)))

    fun speak(phrases: List<Phrase>) {
        mainHandler.post {
            Log.d("TTS_MANAGER", "speak() called, isInitialized=$isInitialized")
            if (!isInitialized) {
                pendingQueue.addAll(phrases)
            } else {
                speaker(phrases)
            }
        }
    }

    fun stopSpeaking() {
        mainHandler.post {
            Log.d("TTS_MANAGER", "stopSpeaking()")
            pendingQueue.clear()
            activeUtterances.clear()
            currentPhrase = null
            tts?.stop()
            if (!held) finishSpeaking()
        }
    }

    fun hold() {
        mainHandler.post {
            held = true
            if (!sessionActive) startSpeaking()
        }
    }

    fun endHold() {
        mainHandler.post {
            if (!held) return@post
            held = false
            if (activeUtterances.isEmpty()) finishSpeaking()
        }
    }

    fun release() {
        mainHandler.removeCallbacksAndMessages(null)
        tts?.stop()
        tts?.shutdown()
        tts = null
        focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        mediaSession.isActive = false
        mediaSession.release()
    }

    private fun speaker(phrases: List<Phrase>) {
        if (!canSpeak()) {
            Log.d("TTS_MANAGER", "skip: headset is gone")
            phrases.forEach { it.onFinished?.invoke(false) }
            if (sessionActive && activeUtterances.isEmpty()) onQueueEmpty()
            return
        }
        // Один раз на пачку: сразу после speak() isSpeaking ещё может быть false
        if (activeUtterances.isNotEmpty() && tts?.isSpeaking != true) {
            Log.w("TTS_MANAGER", "stale utterances without callbacks: ${activeUtterances.keys}, resetting")
            activeUtterances.clear()
        }
        mainHandler.removeCallbacks(closeReplyWindow)
        if (!sessionActive) {
            startSpeaking()
        }
        phrases.mapNotNullTo(sessionChats) { it.chat }
        for (phrase in phrases) {
            utteranceCounter++
            val id = utteranceCounter.toString()
            activeUtterances[id] = phrase
            val result = tts?.speak(phrase.text, TextToSpeech.QUEUE_ADD, null, id)
            Log.d("TTS_MANAGER", "speak id=$id result=$result active=${activeUtterances.keys}")
            if (result != TextToSpeech.SUCCESS) {
                // Для неудачного speak() колбэков не будет — завершаем фразу сами.
                activeUtterances.remove(id)
                phrase.onFinished?.invoke(false)
            }
        }
        if (activeUtterances.isEmpty()) {
            onQueueEmpty()
        }
    }

    private fun onUtteranceFinished(utteranceId: String?, success: Boolean) {
        // Если id уже нет (его убрал stopSpeaking), это запоздавший колбэк — игнорируем,
        // чтобы он не сломал озвучку новых сообщений.
        val phrase = activeUtterances.remove(utteranceId) ?: return
        phrase.onFinished?.invoke(success)
        if (activeUtterances.isEmpty()) {
            onQueueEmpty()
        }
    }

    private fun onQueueEmpty() {
        if (held) return
        if (currentPhrase?.replyTarget != null) {
            mainHandler.removeCallbacks(closeReplyWindow)
            mainHandler.postDelayed(closeReplyWindow, REPLY_WINDOW_MS)
        } else {
            finishSpeaking()
        }
    }

    private fun interruptFromHeadset() {
        if (!sessionActive) return
        Log.d("TTS_MANAGER", "interrupted by headset button")
        stopSpeaking()
        onInterrupted?.invoke()
    }

    private fun nextFromHeadset() {
        if (!sessionActive) return
        val unread = activeUtterances.filterKeys { it != currentId }.values.toList()
        Log.d("TTS_MANAGER", "next track: canReply=${currentPhrase?.replyTarget != null}, unread=${unread.size}, chats=${sessionChats.size}")
        onNextTrack?.invoke(currentPhrase, unread, sessionChats.size > 1)
    }

    private fun startSpeaking() {
        sessionActive = true
        val focusResult = focusRequest?.let { audioManager.requestAudioFocus(it) }
        Log.d(
            "TTS_MANAGER",
            "audio focus request result = $focusResult " +
                    "(${AudioManager.AUDIOFOCUS_REQUEST_GRANTED}=GRANTED, " +
                    "${AudioManager.AUDIOFOCUS_REQUEST_FAILED}=FAILED, " +
                    "${AudioManager.AUDIOFOCUS_REQUEST_DELAYED}=DELAYED)"
        )
        mediaSession.setPlaybackState(buildState(PlaybackState.STATE_PLAYING))
        mediaSession.isActive = true
        playSilence()
    }

    // Речь проигрывает процесс движка TTS, а не наше приложение. Система отдаёт
    // медиакнопки сессии того приложения, которое последним само играло медиа-звук,
    // то есть музыкальному плееру. Короткая тишина из нашего процесса делает
    // последним играющим нас, и кнопки начинают приходить в нашу MediaSession.
    private fun playSilence() {
        try {
            val sampleRate = 8000
            val bytes = ByteArray(sampleRate / 5 * 2) // 200 мс, 16 бит, моно
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(bytes.size)
                .build()
            track.write(bytes, 0, bytes.size)
            track.play()
            mainHandler.postDelayed({ track.release() }, 500L)
        } catch (e: Exception) {
            Log.d("TTS_MANAGER", "silence playback failed: $e")
        }
    }

    private fun finishSpeaking() {
        mainHandler.removeCallbacks(closeReplyWindow)
        sessionActive = false
        currentPhrase = null
        sessionChats.clear()
        val abandonResult = focusRequest?.let { audioManager.abandonAudioFocusRequest(it) }
        Log.d("TTS_MANAGER", "audio focus abandon result = $abandonResult")
        mediaSession.setPlaybackState(buildState(PlaybackState.STATE_STOPPED))
        // Деактивируем сессию, чтобы после озвучки кнопка паузы снова управляла плеером
        mediaSession.isActive = false
    }

    private fun buildState(state: Int): PlaybackState =
        PlaybackState.Builder()
            .setActions(
                PlaybackState.ACTION_PAUSE or
                        PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_STOP or
                        PlaybackState.ACTION_PLAY or
                        PlaybackState.ACTION_SKIP_TO_NEXT
            )
            .setState(state, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
            .build()

    private fun buildFocusRequest(): AudioFocusRequest {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        return AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .build()
    }

    private companion object {
        const val REPLY_WINDOW_MS = 5_000L
    }
}
