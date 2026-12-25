package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.mayaPrefsDataStore: DataStore<Preferences> by preferencesDataStore(name = "maya_ui_prefs")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    DARK("Obsidian"),
    LIGHT("Pearl"),
}

class MayaPreferencesStore(private val context: Context) {

    val themeMode: Flow<ThemeMode> = context.mayaPrefsDataStore.data.map { prefs ->
        safeEnumValueOf(prefs[KEY_THEME_MODE], ThemeMode.DARK)
    }

    val lastAutoReplyMs: Flow<Long> = context.mayaPrefsDataStore.data.map { prefs ->
        prefs[KEY_LAST_AUTO_REPLY_MS] ?: 0L
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.mayaPrefsDataStore.edit { prefs ->
            prefs[KEY_THEME_MODE] = mode.name
        }
    }

    suspend fun recordAutoReplySent(timestampMs: Long) {
        context.mayaPrefsDataStore.edit { prefs ->
            prefs[KEY_LAST_AUTO_REPLY_MS] = timestampMs
        }
    }

    companion object {
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_LAST_AUTO_REPLY_MS = longPreferencesKey("last_auto_reply_ms")
    }
}
