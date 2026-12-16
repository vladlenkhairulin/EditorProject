package com.by.syncope28.arnotes.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import com.by.syncope28.arnotes.SceneKeys
import java.io.IOException
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.appSettingsStore by preferencesDataStore(
    name = "scene_settings",
    produceMigrations = ::appSettingsMigrations
)

internal fun appSettingsMigrations(context: Context) = listOf(
    SharedPreferencesMigration(
        context,
        SceneKeys.PREF_APPEARANCE,
        keysToMigrate = setOf(
            SceneKeys.PREF_DARK_THEME,
            SceneKeys.PREF_SYSTEM_THEME_AT_OVERRIDE,
            SceneKeys.PREF_DYNAMIC_COLOR,
            SceneKeys.NICKNAME_KEY
        )
    ),
    SharedPreferencesMigration(context, SceneKeys.PREF_PROFILE, keysToMigrate = setOf(SceneKeys.NICKNAME_KEY))
)

internal data class SavedAppSettings(
    val darkTheme: Boolean?,
    val dynamicColor: Boolean?,
    val nickname: String
)

internal class AppSettings(private val store: DataStore<Preferences>) {
    constructor(context: Context) : this(context.applicationContext.appSettingsStore)

    private val darkThemeKey = booleanPreferencesKey(SceneKeys.PREF_DARK_THEME)
    private val systemThemeKey = booleanPreferencesKey(SceneKeys.PREF_SYSTEM_THEME_AT_OVERRIDE)
    private val dynamicColorKey = booleanPreferencesKey(SceneKeys.PREF_DYNAMIC_COLOR)
    private val nicknameKey = stringPreferencesKey(SceneKeys.NICKNAME_KEY)
    private val sceneOrderKey = booleanPreferencesKey("scenes_ascending")

    private val preferences = store.data.catch { error ->
        if (error !is IOException) throw error
        emit(emptyPreferences())
    }

    val values = preferences.map {
        SavedAppSettings(it[darkThemeKey], it[dynamicColorKey], it[nicknameKey].orEmpty())
    }.distinctUntilChanged()

    val scenesAscending = preferences.map { it[sceneOrderKey] ?: true }.distinctUntilChanged()

    suspend fun setDarkTheme(value: Boolean, systemDarkTheme: Boolean) {
        store.edit {
            it[darkThemeKey] = value
            it[systemThemeKey] = systemDarkTheme
        }
    }

    suspend fun followSystemThemeIfChanged(systemDarkTheme: Boolean) {
        store.edit {
            if (it[darkThemeKey] != null && it[systemThemeKey] != systemDarkTheme) {
                it.remove(darkThemeKey)
                it.remove(systemThemeKey)
            }
        }
    }

    suspend fun setDynamicColor(value: Boolean) {
        store.edit { it[dynamicColorKey] = value }
    }

    suspend fun saveNickname(value: String) {
        store.edit { it[nicknameKey] = value }
    }

    suspend fun toggleSceneOrder() {
        store.edit { it[sceneOrderKey] = !(it[sceneOrderKey] ?: true) }
    }
}
