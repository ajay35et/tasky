package com.example.ui.legacy.components

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

data class ReminderHealthStatus(
    val notificationsEnabled: Boolean,
    val blockedReminderChannels: Int,
    val exactAlarmsAllowed: Boolean,
    val overlayAllowed: Boolean,
    val fullScreenIntentAllowed: Boolean,
    val batteryOptimizationOff: Boolean
) {
    val notificationsAllowed: Boolean
        get() = notificationsEnabled && blockedReminderChannels == 0

    val allHealthy: Boolean
        get() = notificationsAllowed &&
            exactAlarmsAllowed &&
            overlayAllowed &&
            fullScreenIntentAllowed &&
            batteryOptimizationOff

    val missingCount: Int
        get() = listOf(
            notificationsAllowed,
            exactAlarmsAllowed,
            overlayAllowed,
            fullScreenIntentAllowed,
            batteryOptimizationOff
        ).count { !it }
}

fun checkReminderHealth(context: Context): ReminderHealthStatus {
    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()

    val blockedChannels = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        nm.notificationChannels.count {
            it.id.startsWith("taskflow_reminders") && it.importance == NotificationManager.IMPORTANCE_NONE
        }
    } else {
        0
    }

    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    val exactAlarmsAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        alarmManager.canScheduleExactAlarms()
    } else {
        true
    }

    val overlayAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Settings.canDrawOverlays(context)
    } else {
        true
    }

    val fullScreenIntentAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        nm.canUseFullScreenIntent()
    } else {
        true
    }

    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    val batteryOptimizationOff = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        powerManager.isIgnoringBatteryOptimizations(context.packageName)
    } else {
        true
    }

    return ReminderHealthStatus(
        notificationsEnabled = notificationsEnabled,
        blockedReminderChannels = blockedChannels,
        exactAlarmsAllowed = exactAlarmsAllowed,
        overlayAllowed = overlayAllowed,
        fullScreenIntentAllowed = fullScreenIntentAllowed,
        batteryOptimizationOff = batteryOptimizationOff
    )
}

fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }
    startActivitySafely(context, intent)
}

fun openExactAlarmSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }
    startActivitySafely(context, intent)
}

fun openOverlaySettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    } else {
        Intent(Settings.ACTION_SETTINGS)
    }
    startActivitySafely(context, intent)
}

fun openFullScreenIntentSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    } else {
        openNotificationSettings(context)
        return
    }
    startActivitySafely(context, intent)
}

fun openBatteryOptimizationSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
        val requestIntent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(requestIntent)
            return
        } catch (_: Exception) {
        }

        val listIntent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(listIntent)
            return
        } catch (_: Exception) {
        }
    }
    startActivitySafely(context, Intent(Settings.ACTION_SETTINGS))
}

private fun startActivitySafely(context: Context, intent: Intent) {
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(fallback)
        } catch (_: Exception) {
            context.startActivity(
                Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }
}
