package com.example.data.preference

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Synchronous SharedPreferences mirror for the global `appActive` reminder-engine flag.
 * Allows BroadcastReceivers, BootReceiver, ReminderOverlayActivity, and AppWidgetProviders
 * to check whether Tasky is shut down or active without blocking on DataStore.
 */
object AppActiveStorage {
    private const val PREFS_NAME = "tasky_app_active_prefs"
    private const val KEY_APP_ACTIVE = "app_active"
    private const val KEY_SUPPRESS_INACTIVE_DIALOG_ONCE = "suppress_inactive_dialog_once"

    private val _activeFlow = MutableStateFlow(true)
    @Volatile
    private var loaded = false

    fun observeActive(context: Context): StateFlow<Boolean> {
        ensureLoaded(context)
        return _activeFlow.asStateFlow()
    }

    fun isActive(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_APP_ACTIVE, true)
        _activeFlow.value = active
        loaded = true
        return active
    }

    fun setActive(context: Context, active: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_APP_ACTIVE, active).commit()
        _activeFlow.value = active
        loaded = true
    }

    fun hasKey(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.contains(KEY_APP_ACTIVE)
    }

    fun setSuppressInactiveDialogOnce(context: Context, suppress: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_SUPPRESS_INACTIVE_DIALOG_ONCE, suppress).commit()
    }

    fun consumeSuppressInactiveDialogOnce(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val suppress = prefs.getBoolean(KEY_SUPPRESS_INACTIVE_DIALOG_ONCE, false)
        if (suppress) {
            prefs.edit().putBoolean(KEY_SUPPRESS_INACTIVE_DIALOG_ONCE, false).commit()
        }
        return suppress
    }

    private fun ensureLoaded(context: Context) {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _activeFlow.value = prefs.getBoolean(KEY_APP_ACTIVE, true)
                    loaded = true
                }
            }
        }
    }
}
