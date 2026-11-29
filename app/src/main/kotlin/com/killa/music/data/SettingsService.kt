package com.killa.music.data

import android.content.Context
import com.killa.music.model.AudioQuality
import com.killa.music.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsService(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("killa_settings", Context.MODE_PRIVATE)

    private val _theme = MutableStateFlow(readEnum(KEY_THEME, ThemeMode.System, ThemeMode.entries))
    val themeFlow: StateFlow<ThemeMode> = _theme.asStateFlow()

    var streamingQuality: AudioQuality
        get() = readEnum(KEY_STREAMING, AudioQuality.High, AudioQuality.entries)
        set(value) = prefs.edit().putInt(KEY_STREAMING, value.ordinal).apply()

    var downloadQuality: AudioQuality
        get() = readEnum(KEY_DOWNLOAD, AudioQuality.High, AudioQuality.entries)
        set(value) = prefs.edit().putInt(KEY_DOWNLOAD, value.ordinal).apply()

    var downloadOverWifiOnly: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY, false)
        set(value) = prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply()

    var theme: ThemeMode
        get() = _theme.value
        set(value) {
            prefs.edit().putInt(KEY_THEME, value.ordinal).apply()
            _theme.value = value
        }

    private fun <T> readEnum(key: String, fallback: T, values: List<T>): T {
        val raw = prefs.getInt(key, (fallback as Enum<*>).ordinal)
        return values.getOrNull(raw) ?: fallback
    }

    private companion object {
        const val KEY_STREAMING = "streaming_quality"
        const val KEY_DOWNLOAD = "download_quality"
        const val KEY_WIFI_ONLY = "download_wifi_only"
        const val KEY_THEME = "theme"
    }
}
