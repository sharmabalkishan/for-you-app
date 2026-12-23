package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "foryou_prefs")

class PreferencesManager(context: Context) {
    private val appContext = context.applicationContext

    private val voiceOpenKey = booleanPreferencesKey("voice_open_enabled")
    private val voicePostTapKey = booleanPreferencesKey("voice_post_tap_enabled")
    private val recentMemesKey = stringSetPreferencesKey("recent_memes")

    val voiceOpenEnabled: Flow<Boolean> = appContext.dataStore.data.map { it[voiceOpenKey] ?: true }
    val voicePostTapEnabled: Flow<Boolean> = appContext.dataStore.data.map { it[voicePostTapKey] ?: true }
    val recentMemes: Flow<Set<String>> = appContext.dataStore.data.map { it[recentMemesKey] ?: emptySet() }

    suspend fun setVoiceOpenEnabled(enabled: Boolean) {
        appContext.dataStore.edit { it[voiceOpenKey] = enabled }
    }

    suspend fun setVoicePostTapEnabled(enabled: Boolean) {
        appContext.dataStore.edit { it[voicePostTapKey] = enabled }
    }

    suspend fun addRecentMeme(id: String) {
        appContext.dataStore.edit { prefs ->
            val current = prefs[recentMemesKey]?.toMutableSet() ?: mutableSetOf()
            current.add(id)
            prefs[recentMemesKey] = current.take(20).toSet()
        }
    }
}
