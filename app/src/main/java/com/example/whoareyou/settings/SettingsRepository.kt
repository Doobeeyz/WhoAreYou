package com.example.whoareyou.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

private val notificationsKey = booleanPreferencesKey("notifications_enabled")
private val callsKey = booleanPreferencesKey("calls_enabled")
private val speakAuthorKey = booleanPreferencesKey("speak_author")
private val speakTextKey = booleanPreferencesKey("speak_text")
private val voiceReplyKey = booleanPreferencesKey("voice_reply")

data class VoiceoverSettings(
    val notifications: Boolean,
    val calls: Boolean,
    val speakAuthor: Boolean = true,
    val speakText: Boolean = true,
    val voiceReply: Boolean = true
)

fun getVoiceoverSettingsFlow(context: Context): Flow<VoiceoverSettings> =
    context.dataStore.data.map { preferences ->
        VoiceoverSettings(
            notifications = preferences[notificationsKey] ?: true,
            calls = preferences[callsKey] ?: true,
            speakAuthor = preferences[speakAuthorKey] ?: true,
            speakText = preferences[speakTextKey] ?: true,
            voiceReply = preferences[voiceReplyKey] ?: true
        )
    }

suspend fun setNotificationsEnabled(context: Context, value: Boolean) {
    context.dataStore.edit { preferences -> preferences[notificationsKey] = value }
}

suspend fun setCallsEnabled(context: Context, value: Boolean) {
    context.dataStore.edit { preferences -> preferences[callsKey] = value }
}

suspend fun setSpeakAuthor(context: Context, value: Boolean) {
    context.dataStore.edit { preferences -> preferences[speakAuthorKey] = value }
}

suspend fun setVoiceReply(context: Context, value: Boolean) {
    context.dataStore.edit { preferences -> preferences[voiceReplyKey] = value }
}

suspend fun setSpeakText(context: Context, value: Boolean) {
    context.dataStore.edit { preferences -> preferences[speakTextKey] = value }
}
