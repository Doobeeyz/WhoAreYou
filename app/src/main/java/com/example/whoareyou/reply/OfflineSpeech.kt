package com.example.whoareyou.reply

import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

object OfflineSpeech {
    private const val TAG = "VOICE_REPLY"
    private const val LANGUAGE = "ru-RU"

    fun recognizerIntent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)

    fun isAvailable(context: Context): Boolean =
        SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
    fun checkModelMissing(context: Context, onResult: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !isAvailable(context)) return
        val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
        recognizer.checkRecognitionSupport(
            recognizerIntent(),
            context.mainExecutor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    Log.d(
                        TAG,
                        "installed=${support.installedOnDeviceLanguages} " +
                                "pending=${support.pendingOnDeviceLanguages} " +
                                "downloadable=${support.supportedOnDeviceLanguages}"
                    )
                    onResult(
                        LANGUAGE !in support.installedOnDeviceLanguages &&
                                LANGUAGE in support.supportedOnDeviceLanguages
                    )
                    recognizer.destroy()
                }

                override fun onError(error: Int) {
                    Log.d(TAG, "support check failed: $error")
                    recognizer.destroy()
                }
            }
        )
    }

    fun requestModelDownload(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !isAvailable(context)) return
        SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            .triggerModelDownload(recognizerIntent())
    }
}
