package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore by preferencesDataStore(name = "zipforge_settings")

enum class ThemeMode(val key: String, val labelBn: String) {
    SYSTEM("system", "সিস্টেম ডিফল্ট"),
    LIGHT("light", "লাইট মোড"),
    DARK("dark", "ডার্ক মোড")
}

data class UserSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val defaultPackagePrefix: String = "com.zipforge",
    val defaultOrientation: String = "portrait"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val PACKAGE_PREFIX = stringPreferencesKey("default_package_prefix")
        val DEFAULT_ORIENTATION = stringPreferencesKey("default_orientation")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        val modeKey = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.key
        UserSettings(
            themeMode = ThemeMode.entries.firstOrNull { it.key == modeKey } ?: ThemeMode.SYSTEM,
            defaultPackagePrefix = prefs[Keys.PACKAGE_PREFIX] ?: "com.zipforge",
            defaultOrientation = prefs[Keys.DEFAULT_ORIENTATION] ?: "portrait"
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { it[Keys.THEME_MODE] = mode.key }
    }

    suspend fun setDefaultPackagePrefix(prefix: String) {
        context.settingsDataStore.edit { it[Keys.PACKAGE_PREFIX] = prefix }
    }

    suspend fun setDefaultOrientation(orientation: String) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_ORIENTATION] = orientation }
    }
}
