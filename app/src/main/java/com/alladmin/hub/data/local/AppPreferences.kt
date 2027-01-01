package com.alladmin.hub.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.alladmin.hub.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "admin_hub_prefs")

data class UserPreferences(
    val isGridView: Boolean = true,
    val openExternallyByDefault: Boolean = false,
    val githubRepo: String = BuildConfig.GITHUB_REPO,
    val autoCheckUpdates: Boolean = true,
    val checkIntervalHours: Int = 6,
    val biometricLockEnabled: Boolean = false,
    val darkThemeEnabled: Boolean = true,
    val lastNotifiedVersion: String = ""
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val IS_GRID_VIEW = booleanPreferencesKey("is_grid_view")
        val OPEN_EXTERNALLY = booleanPreferencesKey("open_externally_default")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val AUTO_CHECK_UPDATES = booleanPreferencesKey("auto_check_updates")
        val CHECK_INTERVAL_HOURS = intPreferencesKey("check_interval_hours")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock_enabled")
        val DARK_THEME = booleanPreferencesKey("dark_theme_enabled")
        val LAST_NOTIFIED_VERSION = stringPreferencesKey("last_notified_version")
    }

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        UserPreferences(
            isGridView = prefs[Keys.IS_GRID_VIEW] ?: true,
            openExternallyByDefault = prefs[Keys.OPEN_EXTERNALLY] ?: false,
            githubRepo = prefs[Keys.GITHUB_REPO] ?: BuildConfig.GITHUB_REPO,
            autoCheckUpdates = prefs[Keys.AUTO_CHECK_UPDATES] ?: true,
            checkIntervalHours = prefs[Keys.CHECK_INTERVAL_HOURS] ?: 6,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            darkThemeEnabled = prefs[Keys.DARK_THEME] ?: true,
            lastNotifiedVersion = prefs[Keys.LAST_NOTIFIED_VERSION] ?: ""
        )
    }

    suspend fun setGridView(isGrid: Boolean) {
        context.dataStore.edit { it[Keys.IS_GRID_VIEW] = isGrid }
    }

    suspend fun setOpenExternally(externally: Boolean) {
        context.dataStore.edit { it[Keys.OPEN_EXTERNALLY] = externally }
    }

    suspend fun setGithubRepo(repo: String) {
        context.dataStore.edit { it[Keys.GITHUB_REPO] = repo.trim() }
    }

    suspend fun setAutoCheckUpdates(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_CHECK_UPDATES] = enabled }
    }

    suspend fun setCheckIntervalHours(hours: Int) {
        context.dataStore.edit { it[Keys.CHECK_INTERVAL_HOURS] = hours.coerceIn(1, 24) }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_LOCK] = enabled }
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setLastNotifiedVersion(version: String) {
        context.dataStore.edit { it[Keys.LAST_NOTIFIED_VERSION] = version }
    }
}
