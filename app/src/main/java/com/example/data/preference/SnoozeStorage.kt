package com.example.data.preference

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Lightweight, schema-free SharedPreferences store for active snoozed task trigger timestamps.
 * Ensures snoozed alarms survive process death/reboot and appear on the Dashboard & widget.
 */
object SnoozeStorage {
    private const val PREFS_NAME = "tasky_pending_snoozes"
    private const val KEY_PREFIX = "snooze_"
    private const val ATTEMPT_PREFIX = "attempt_"

    private val _snoozesFlow = MutableStateFlow<Map<Int, Long>>(emptyMap())
    @Volatile
    private var loaded = false

    fun observeSnoozes(context: Context): StateFlow<Map<Int, Long>> {
        ensureLoaded(context)
        return _snoozesFlow.asStateFlow()
    }

    fun saveSnooze(context: Context, taskId: Int, snoozeTimeMillis: Long) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putLong("$KEY_PREFIX$taskId", snoozeTimeMillis).commit()
        _snoozesFlow.value = readAllInternal(prefs)
        loaded = true
    }

    fun clearSnooze(context: Context, taskId: Int) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.contains("$KEY_PREFIX$taskId")) {
            prefs.edit().remove("$KEY_PREFIX$taskId").commit()
        }
        _snoozesFlow.value = readAllInternal(prefs)
        loaded = true
    }

    fun getSnoozeTime(context: Context, taskId: Int): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong("$KEY_PREFIX$taskId", 0L)
    }

    fun getAllSnoozes(context: Context): Map<Int, Long> {
        ensureLoaded(context)
        return _snoozesFlow.value
    }

    fun getAttemptCount(context: Context, taskId: Int): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getInt("$ATTEMPT_PREFIX$taskId", 0)
    }

    fun setAttemptCount(context: Context, taskId: Int, count: Int) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt("$ATTEMPT_PREFIX$taskId", count.coerceAtLeast(1)).commit()
    }

    fun recordAttemptOnFire(context: Context, taskId: Int, isSnooze: Boolean): Int {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val nextAttempt = if (isSnooze) {
            val prev = prefs.getInt("$ATTEMPT_PREFIX$taskId", 1).coerceAtLeast(1)
            prev + 1
        } else {
            1
        }
        prefs.edit().putInt("$ATTEMPT_PREFIX$taskId", nextAttempt).commit()
        return nextAttempt
    }

    fun clearAttemptCount(context: Context, taskId: Int) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.contains("$ATTEMPT_PREFIX$taskId")) {
            prefs.edit().remove("$ATTEMPT_PREFIX$taskId").commit()
        }
    }

    private fun ensureLoaded(context: Context) {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _snoozesFlow.value = readAllInternal(prefs)
                    loaded = true
                }
            }
        }
    }

    private fun readAllInternal(prefs: android.content.SharedPreferences): Map<Int, Long> {
        val result = mutableMapOf<Int, Long>()
        for ((key, value) in prefs.all) {
            if (key.startsWith(KEY_PREFIX) && value is Long && value > 0L) {
                val id = key.removePrefix(KEY_PREFIX).toIntOrNull()
                if (id != null) {
                    result[id] = value
                }
            }
        }
        return result
    }
}
