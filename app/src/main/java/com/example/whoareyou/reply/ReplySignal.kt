package com.example.whoareyou.reply

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

class ReplySignal(private val kind: Kind, private val headset: Boolean) {
    enum class Kind(val tones: List<Double>) {
        SPEAK(listOf(660.0, 990.0)),
        CANCELLED(listOf(440.0, 294.0))
    }

    // Гарнитура включает звук не сразу и съедает начало
    private val leadMs = if (headset) 600 else 100
    private var track: AudioTrack? = null

    val durationMs: Long = leadMs + TONES_MS + 100L

    fun play() {
        val samples = samples(kind, leadMs)
        track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(
                        if (headset) AudioAttributes.USAGE_VOICE_COMMUNICATION
                        else AudioAttributes.USAGE_MEDIA
                    )
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(samples.size * 2)
            .build()
            .apply {
                write(samples, 0, samples.size)
                // Через 6 секунд молчания приложения Android отключает микрофон гарнитуры
                if (headset) setLoopPoints(samples.size - count(TAIL_MS), samples.size, -1)
                play()
            }
    }

    fun stop() {
        track?.release()
        track = null
    }

    companion object {
        const val SAMPLE_RATE = 16_000
        const val TONES_MS = 300
        const val TAIL_MS = 1_000
        private const val FADE_MS = 10
        private const val AMPLITUDE = 0.6 * Short.MAX_VALUE

        fun count(ms: Int): Int = SAMPLE_RATE * ms / 1000

        fun samples(kind: Kind, leadMs: Int): ShortArray {
            val result = ShortArray(count(leadMs + TONES_MS + TAIL_MS))
            val toneLength = count(TONES_MS / 2)
            val fade = count(FADE_MS).toDouble()
            for ((index, frequency) in kind.tones.withIndex()) {
                val start = count(leadMs) + index * toneLength
                for (i in 0 until toneLength) {
                    val volume = min(1.0, min(i, toneLength - 1 - i) / fade)
                    result[start + i] =
                        (AMPLITUDE * volume * sin(2 * PI * frequency * i / SAMPLE_RATE)).toInt().toShort()
                }
            }
            return result
        }
    }
}
