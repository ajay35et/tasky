package com.example.data.preference

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings_pref")

class SettingsDataStore(private val context: Context) {

    companion object {
        val THEME_KEY = stringPreferencesKey("theme")
        val ACCENT_COLOR_KEY = stringPreferencesKey("accent_color")
        val VIBRATION_KEY = booleanPreferencesKey("vibration")
        val SOUND_KEY = stringPreferencesKey("sound")
        val DEFAULT_REMINDER_OFFSET_KEY = intPreferencesKey("default_reminder_offset")
        val BIOMETRIC_LOCK_KEY = booleanPreferencesKey("biometric_lock")
        val FIRST_DAY_OF_WEEK_KEY = intPreferencesKey("first_day_of_week")
        val TIME_FORMAT_24H_KEY = booleanPreferencesKey("time_format_24h")
        val USERNAME_KEY = stringPreferencesKey("username")
        val OVERLAY_PROMPT_SHOWN_KEY = booleanPreferencesKey("overlay_prompt_shown")
        val CATEGORIES_V2_DONE_KEY = booleanPreferencesKey("categories_v2_done")
        val REMINDER_SETUP_PROMPT_SHOWN_KEY = booleanPreferencesKey("reminder_setup_prompt_shown")
        val BETA_TESTER_KEY = booleanPreferencesKey("beta_tester_enabled")
        val AUTO_UPDATE_NOTIFICATIONS_KEY = booleanPreferencesKey("auto_update_notifications_enabled")
        val LAST_NOTIFIED_VERSION_CODE_KEY = intPreferencesKey("last_notified_version_code")
        val LAST_UPDATE_CHECK_TIME_KEY = longPreferencesKey("last_update_check_time")
        val NOTIFICATIONS_MUTED_KEY = booleanPreferencesKey("notifications_muted")
        val APP_ACTIVE_KEY = booleanPreferencesKey("app_active")
        val REPEAT_DEDUP_DONE_KEY = booleanPreferencesKey("repeat_dedup_done")
        val LAST_AUTO_BACKUP_TIME_KEY = longPreferencesKey("last_auto_backup_time_millis")
    }

    val themeFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[THEME_KEY] ?: "LIGHT"
    }

    val accentColorFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[ACCENT_COLOR_KEY] ?: "#7462DB"
    }

    val vibrationFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[VIBRATION_KEY] ?: true
    }

    val soundFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[SOUND_KEY] ?: "default"
    }

    val defaultReminderOffsetFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[DEFAULT_REMINDER_OFFSET_KEY] ?: 0 // at event time
    }

    val biometricLockFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[BIOMETRIC_LOCK_KEY] ?: false
    }

    val firstDayOfWeekFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[FIRST_DAY_OF_WEEK_KEY] ?: 2 // Monday is 2, Sunday is 1
    }

    val timeFormat24hFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[TIME_FORMAT_24H_KEY] ?: false
    }

    val usernameFlow: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[USERNAME_KEY] ?: "Ajay"
    }

    val overlayPromptShownFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[OVERLAY_PROMPT_SHOWN_KEY] ?: false
    }

    val categoriesV2DoneFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[CATEGORIES_V2_DONE_KEY] ?: false
    }

    val reminderSetupPromptShownFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[REMINDER_SETUP_PROMPT_SHOWN_KEY] ?: false
    }

    val betaTesterFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[BETA_TESTER_KEY] ?: false
    }

    val autoUpdateNotificationsFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[AUTO_UPDATE_NOTIFICATIONS_KEY] ?: true
    }

    val lastNotifiedVersionCodeFlow: Flow<Int> = context.dataStore.data.map { preferences ->
        preferences[LAST_NOTIFIED_VERSION_CODE_KEY] ?: 0
    }

    val lastUpdateCheckTimeFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_UPDATE_CHECK_TIME_KEY] ?: 0L
    }

    val notificationsMutedFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[NOTIFICATIONS_MUTED_KEY] ?: false
    }

    val appActiveFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[APP_ACTIVE_KEY] ?: true
    }

    val repeatDedupDoneFlow: Flow<Boolean> = context.dataStore.data.map { preferences ->
        preferences[REPEAT_DEDUP_DONE_KEY] ?: false
    }

    val lastAutoBackupTimeMillisFlow: Flow<Long> = context.dataStore.data.map { preferences ->
        preferences[LAST_AUTO_BACKUP_TIME_KEY] ?: 0L
    }

    suspend fun setTheme(theme: String) {
        context.dataStore.edit { preferences ->
            preferences[THEME_KEY] = theme
        }
    }

    suspend fun setAccentColor(colorHex: String) {
        context.dataStore.edit { preferences ->
            preferences[ACCENT_COLOR_KEY] = colorHex
        }
    }

    suspend fun setVibration(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[VIBRATION_KEY] = enabled
        }
    }

    suspend fun setSound(sound: String) {
        context.dataStore.edit { preferences ->
            preferences[SOUND_KEY] = sound
        }
    }

    suspend fun setDefaultReminderOffset(offset: Int) {
        context.dataStore.edit { preferences ->
            preferences[DEFAULT_REMINDER_OFFSET_KEY] = offset
        }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[BIOMETRIC_LOCK_KEY] = enabled
        }
    }

    suspend fun setFirstDayOfWeek(firstDay: Int) {
        context.dataStore.edit { preferences ->
            preferences[FIRST_DAY_OF_WEEK_KEY] = firstDay
        }
    }

    suspend fun setTimeFormat24h(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[TIME_FORMAT_24H_KEY] = enabled
        }
    }

    suspend fun setUsername(name: String) {
        context.dataStore.edit { preferences ->
            preferences[USERNAME_KEY] = name
        }
    }

    suspend fun setOverlayPromptShown(shown: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[OVERLAY_PROMPT_SHOWN_KEY] = shown
        }
    }

    suspend fun setCategoriesV2Done(done: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[CATEGORIES_V2_DONE_KEY] = done
        }
    }

    suspend fun setReminderSetupPromptShown(shown: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[REMINDER_SETUP_PROMPT_SHOWN_KEY] = shown
        }
    }

    suspend fun setBetaTester(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[BETA_TESTER_KEY] = enabled
        }
    }

    suspend fun setAutoUpdateNotifications(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[AUTO_UPDATE_NOTIFICATIONS_KEY] = enabled
        }
    }

    suspend fun setLastNotifiedVersionCode(versionCode: Int) {
        context.dataStore.edit { preferences ->
            preferences[LAST_NOTIFIED_VERSION_CODE_KEY] = versionCode
        }
    }

    suspend fun setLastUpdateCheckTime(timestampMillis: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_UPDATE_CHECK_TIME_KEY] = timestampMillis
        }
    }

    suspend fun setNotificationsMuted(muted: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[NOTIFICATIONS_MUTED_KEY] = muted
        }
    }

    suspend fun setAppActive(active: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[APP_ACTIVE_KEY] = active
        }
    }

    suspend fun setRepeatDedupDone(done: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[REPEAT_DEDUP_DONE_KEY] = done
        }
    }

    suspend fun setLastAutoBackupTimeMillis(timestampMillis: Long) {
        context.dataStore.edit { preferences ->
            preferences[LAST_AUTO_BACKUP_TIME_KEY] = timestampMillis
        }
    }
}
