package com.example.data.preference

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight, synchronous SharedPreferences mirror for the global "Mute all reminders" switch.
 * Lets BroadcastReceivers, BootReceiver, and AppWidgetProviders read the mute flag synchronously
 * without starting coroutines or touching Room/DataStore.
 */
object MuteStorage {
    private const val PREFS_NAME = "tasky_mute_prefs"
    private const val KEY_MUTED = "notifications_muted"

    private val _mutedFlow = MutableStateFlow(false)
    @Volatile
    private var loaded = false

    fun observeMuted(context: Context): StateFlow<Boolean> {
        ensureLoaded(context)
        return _mutedFlow.asStateFlow()
    }

    fun isMuted(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val muted = prefs.getBoolean(KEY_MUTED, false)
        _mutedFlow.value = muted
        loaded = true
        return muted
    }

    fun setMuted(context: Context, muted: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_MUTED, muted).commit()
        _mutedFlow.value = muted
        loaded = true
    }

    fun hasKey(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.contains(KEY_MUTED)
    }

    private fun ensureLoaded(context: Context) {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _mutedFlow.value = prefs.getBoolean(KEY_MUTED, false)
                    loaded = true
                }
            }
        }
    }
}
