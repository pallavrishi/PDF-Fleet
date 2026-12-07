package com.example.core

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.smartDocDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "smart_doc_preferences"
)

enum class AppLanguage(val code: String) {
    ENGLISH("en"),
    HINDI("hi");

    companion object {
        fun fromCode(code: String?): AppLanguage {
            return entries.firstOrNull { it.code == code } ?: ENGLISH
        }
    }
}

enum class AppThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): AppThemeMode? {
            return entries.firstOrNull { it.code == code }
        }
    }
}

data class UserPreferences(
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val isDarkTheme: Boolean = false,
    val requireCloudAiConsent: Boolean = true,
    val hasGrantedCloudAiConsent: Boolean = false,
    val favouriteFileNames: Set<String> = emptySet(),
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val LANGUAGE = stringPreferencesKey("app_language")
        val THEME_MODE = stringPreferencesKey("app_theme_mode")
        val IS_DARK_THEME = booleanPreferencesKey("is_dark_theme")
        val REQUIRE_CLOUD_AI_CONSENT = booleanPreferencesKey("require_cloud_ai_consent")
        val HAS_GRANTED_CLOUD_AI_CONSENT = booleanPreferencesKey("has_granted_cloud_ai_consent")
        val FAVOURITE_FILE_NAMES = stringSetPreferencesKey("favourite_file_names")
    }

    val userPreferencesFlow: Flow<UserPreferences> = context.smartDocDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs ->
            val explicitMode = AppThemeMode.fromCode(prefs[Keys.THEME_MODE])
            val legacyDark = prefs[Keys.IS_DARK_THEME]
            val resolvedMode = explicitMode ?: when (legacyDark) {
                true -> AppThemeMode.DARK
                false -> AppThemeMode.LIGHT
                null -> AppThemeMode.SYSTEM
            }
            UserPreferences(
                language = AppLanguage.fromCode(prefs[Keys.LANGUAGE]),
                themeMode = resolvedMode,
                isDarkTheme = resolvedMode == AppThemeMode.DARK,
                requireCloudAiConsent = prefs[Keys.REQUIRE_CLOUD_AI_CONSENT] ?: true,
                hasGrantedCloudAiConsent = prefs[Keys.HAS_GRANTED_CLOUD_AI_CONSENT] ?: false,
                favouriteFileNames = prefs[Keys.FAVOURITE_FILE_NAMES] ?: emptySet(),
            )
        }

    suspend fun setLanguage(language: AppLanguage) {
        context.smartDocDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE] = language.code
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.smartDocDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.code
            prefs[Keys.IS_DARK_THEME] = (mode == AppThemeMode.DARK)
        }
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        setThemeMode(if (isDark) AppThemeMode.DARK else AppThemeMode.LIGHT)
    }

    suspend fun setRequireCloudAiConsent(requireConsent: Boolean) {
        context.smartDocDataStore.edit { prefs ->
            prefs[Keys.REQUIRE_CLOUD_AI_CONSENT] = requireConsent
        }
    }

    suspend fun setCloudAiConsentGranted(granted: Boolean) {
        context.smartDocDataStore.edit { prefs ->
            prefs[Keys.HAS_GRANTED_CLOUD_AI_CONSENT] = granted
        }
    }

    suspend fun toggleFavourite(fileName: String): Boolean {
        var added = false
        context.smartDocDataStore.edit { prefs ->
            val current = prefs[Keys.FAVOURITE_FILE_NAMES]?.toMutableSet() ?: mutableSetOf()
            if (current.contains(fileName)) {
                current.remove(fileName)
                added = false
            } else {
                current.add(fileName)
                added = true
            }
            prefs[Keys.FAVOURITE_FILE_NAMES] = current
        }
        return added
    }

    suspend fun replaceFavouriteFileName(oldName: String, newName: String) {
        context.smartDocDataStore.edit { prefs ->
            val current = prefs[Keys.FAVOURITE_FILE_NAMES]?.toMutableSet() ?: return@edit
            if (current.remove(oldName)) {
                current.add(newName)
                prefs[Keys.FAVOURITE_FILE_NAMES] = current
            }
        }
    }

    suspend fun removeFavourite(fileName: String) {
        context.smartDocDataStore.edit { prefs ->
            val current = prefs[Keys.FAVOURITE_FILE_NAMES]?.toMutableSet() ?: return@edit
            if (current.remove(fileName)) {
                prefs[Keys.FAVOURITE_FILE_NAMES] = current
            }
        }
    }
}
