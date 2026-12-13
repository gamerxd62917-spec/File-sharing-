package com.example.data

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.sharePizzaPrefs by preferencesDataStore(name = "sharepizza_settings")

data class UserPreferences(
    val isDarkTheme: Boolean = true,
    val languageCode: String = "en",
    val deviceName: String = defaultDeviceLabel(),
    val defaultChunkSizeKb: Int = 256,
    val signalingServerUrl: String = ""
)

private fun defaultDeviceLabel(): String {
    val manufacturer = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
    val model = Build.MODEL.orEmpty()
    return if (model.startsWith(manufacturer, ignoreCase = true)) model
    else "$manufacturer $model".trim().ifBlank { "Android Device" }
}

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val CHUNK_SIZE_KB = intPreferencesKey("chunk_size_kb")
        val SIGNALING_URL = stringPreferencesKey("signaling_url")
    }

    val preferencesFlow: Flow<UserPreferences> = context.sharePizzaPrefs.data.map { prefs ->
        UserPreferences(
            isDarkTheme = prefs[Keys.IS_DARK_THEME] ?: true,
            languageCode = prefs[Keys.LANGUAGE_CODE] ?: "en",
            deviceName = prefs[Keys.DEVICE_NAME]?.takeIf { it.isNotBlank() } ?: defaultDeviceLabel(),
            defaultChunkSizeKb = prefs[Keys.CHUNK_SIZE_KB] ?: 256,
            signalingServerUrl = prefs[Keys.SIGNALING_URL] ?: ""
        )
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.sharePizzaPrefs.edit { it[Keys.IS_DARK_THEME] = isDark }
    }

    suspend fun setLanguage(code: String) {
        context.sharePizzaPrefs.edit { it[Keys.LANGUAGE_CODE] = code }
    }

    suspend fun setDeviceName(name: String) {
        val cleaned = name.trim().take(48)
        if (cleaned.isNotEmpty()) {
            context.sharePizzaPrefs.edit { it[Keys.DEVICE_NAME] = cleaned }
        }
    }

    suspend fun setChunkSizeKb(kb: Int) {
        context.sharePizzaPrefs.edit { it[Keys.CHUNK_SIZE_KB] = kb.coerceIn(64, 512) }
    }

    suspend fun setSignalingServerUrl(url: String) {
        context.sharePizzaPrefs.edit { it[Keys.SIGNALING_URL] = url.trim() }
    }
}
