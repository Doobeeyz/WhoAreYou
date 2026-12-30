package com.example.whoareyou.reply

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification

class ReplyTarget private constructor(
    private val action: Notification.Action
) {
    @Throws(PendingIntent.CanceledException::class)
    fun send(context: Context, text: String) {
        val inputs = action.remoteInputs
        val results = Bundle()
        inputs.filter { it.allowFreeFormInput }.forEach { results.putCharSequence(it.resultKey, text) }
        val intent = Intent()
        RemoteInput.addResultsToIntent(inputs, intent, results)
        RemoteInput.setResultsSource(intent, RemoteInput.SOURCE_FREE_FORM_INPUT)
        action.actionIntent.send(context, 0, intent)
    }

    companion object {
        fun from(sbn: StatusBarNotification): ReplyTarget? {
            val notification = sbn.notification ?: return null
            val actions = notification.actions.orEmpty().toList() +
                    Notification.WearableExtender(notification).actions
            return actions
                .filter { action ->
                    action.actionIntent != null &&
                            !action.isAuthenticationRequired &&
                            action.remoteInputs.orEmpty().any { it.allowFreeFormInput }
                }
                .let { replies ->
                    replies.firstOrNull {
                        it.semanticAction == Notification.Action.SEMANTIC_ACTION_REPLY
                    } ?: replies.firstOrNull()
                }
                ?.let { ReplyTarget(it) }
        }
    }
}
