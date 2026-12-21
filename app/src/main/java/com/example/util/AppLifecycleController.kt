package com.example.util

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.model.ReminderHistory
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.SettingsDataStore
import com.example.data.preference.SnoozeStorage
import com.example.data.recurrence.RecurrenceHelper
import com.example.receiver.ScheduleResult
import com.example.receiver.TaskAlarmScheduler
import com.example.ui.shortcut.ShortcutActionActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Shared controller for shutting down and activating Tasky's reminder engine,
 * as well as keeping the launcher long-press dynamic shortcut in sync.
 */
object AppLifecycleController {
    private const val TAG = "AppLifecycleController"
    private const val SHORTCUT_ID_TOGGLE = "tasky_toggle_active_shortcut"
    private const val UPDATE_NOTIFICATION_ID = 94001
    private const val UPDATE_CHANNEL_ID = "tasky_app_updates"

    fun publishDynamicShortcut(context: Context, isActive: Boolean) {
        try {
            val appCtx = context.applicationContext
            val action = if (isActive) {
                ShortcutActionActivity.ACTION_SHUTDOWN
            } else {
                ShortcutActionActivity.ACTION_ACTIVATE
            }
            val label = if (isActive) "Shut down Tasky" else "Activate Tasky"
            val iconRes = if (isActive) {
                R.drawable.ic_shortcut_shutdown
            } else {
                R.drawable.ic_shortcut_activate
            }

            val shortcutIntent = Intent(appCtx, ShortcutActionActivity::class.java).apply {
                this.action = action
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }

            val shortcut = ShortcutInfoCompat.Builder(appCtx, SHORTCUT_ID_TOGGLE)
                .setShortLabel(label)
                .setLongLabel(label)
                .setIcon(IconCompat.createWithResource(appCtx, iconRes))
                .setIntent(shortcutIntent)
                .build()

            ShortcutManagerCompat.setDynamicShortcuts(appCtx, listOf(shortcut))
        } catch (e: Exception) {
            Log.w(TAG, "Failed to update dynamic shortcut", e)
        }
    }

    suspend fun shutDownApp(
        context: Context,
        database: AppDatabase,
        settingsDataStore: SettingsDataStore
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        AppActiveStorage.setActive(appCtx, false)
        settingsDataStore.setAppActive(false)

        val scheduler = TaskAlarmScheduler(appCtx)
        val taskDao = database.taskDao()

        try {
            val pending = taskDao.getPendingAlarms()
            for (task in pending) {
                scheduler.cancelAlarm(task)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed cancelling pending alarms on shutdown", e)
        }

        try {
            val snoozes = SnoozeStorage.getAllSnoozes(appCtx)
            for (taskId in snoozes.keys) {
                scheduler.cancelAlarmById(taskId)
                SnoozeStorage.clearSnooze(appCtx, taskId)
                SnoozeStorage.clearAttemptCount(appCtx, taskId)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed cancelling snooze alarms on shutdown", e)
        }

        dismissActiveReminderNotifications(appCtx)
        closeAllOverlays(appCtx)
        publishDynamicShortcut(appCtx, isActive = false)
        notifyWidgetUpdate(appCtx)
    }

    suspend fun activateApp(
        context: Context,
        database: AppDatabase,
        settingsDataStore: SettingsDataStore
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        AppActiveStorage.setActive(appCtx, true)
        settingsDataStore.setAppActive(true)

        val scheduler = TaskAlarmScheduler(appCtx)
        val taskDao = database.taskDao()
        val historyDao = database.reminderHistoryDao()
        val now = System.currentTimeMillis()

        try {
            val activeTasks = taskDao.getAllActiveNonStaticTasks()
            for (task in activeTasks) {
                if (task.isStatic || task.isCompleted || task.isArchived) continue

                if (RecurrenceHelper.isRepeating(task)) {
                    val baseTime = RecurrenceHelper.baseEventTime(task)
                    val offsetMillis = if (task.reminderOffsetMinutes >= 0) {
                        task.reminderOffsetMinutes * 60_000L
                    } else {
                        0L
                    }
                    val baseTrigger = if (task.reminderOffsetMinutes >= 0) baseTime - offsetMillis else baseTime

                    val syncedTask = if (baseTrigger < now || baseTime < now) {
                        val advanced = RecurrenceHelper.nextOccurrence(task, now)
                        if (advanced != task) {
                            taskDao.updateTask(advanced)
                            advanced
                        } else {
                            task
                        }
                    } else {
                        task
                    }

                    if (syncedTask.reminderOffsetMinutes >= 0) {
                        scheduler.scheduleAlarm(syncedTask)
                    }
                } else {
                    if (task.reminderOffsetMinutes < 0) continue
                    val baseTime = RecurrenceUtils.baseEventTime(task)
                    val triggerTime = baseTime - (task.reminderOffsetMinutes * 60_000L)
                    val isPastEnd = task.endTime > 0L && now > task.endTime

                    if (triggerTime >= now) {
                        scheduler.scheduleAlarm(task)
                    } else if (isPastEnd || triggerTime < now) {
                        // One-time task whose trigger passed while Tasky was shut down
                        if (task.lastReminderTime < triggerTime) {
                            taskDao.updateTask(task.copy(lastReminderTime = now))
                            historyDao.insertHistory(
                                ReminderHistory(
                                    taskId = task.id,
                                    taskTitle = task.title,
                                    actionTaken = "EXPIRED"
                                )
                            )
                        }
                        if (!isPastEnd && task.endTime > 0L && now <= task.endTime) {
                            val res = scheduler.scheduleAlarm(task)
                            if (res == ScheduleResult.EXPIRED) {
                                SnoozeStorage.clearAttemptCount(appCtx, task.id)
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error re-syncing tasks on activate", e)
        }

        publishDynamicShortcut(appCtx, isActive = true)
        notifyWidgetUpdate(appCtx)
    }

    fun dismissActiveReminderNotifications(context: Context) {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                for (sbn in nm.activeNotifications) {
                    val isUpdateNotif = sbn.id == UPDATE_NOTIFICATION_ID ||
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                            sbn.notification.channelId == UPDATE_CHANNEL_ID)
                    if (!isUpdateNotif) {
                        nm.cancel(sbn.tag, sbn.id)
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed dismissing active reminder notifications", e)
        }
    }

    fun closeAllOverlays(context: Context) {
        try {
            val closeIntent = Intent(TaskAlarmScheduler.ACTION_CLOSE_OVERLAY).apply {
                setPackage(context.packageName)
                putExtra(TaskAlarmScheduler.EXTRA_CLOSE_ALL, true)
            }
            context.sendBroadcast(closeIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Failed broadcasting overlay close", e)
        }
    }

    fun notifyWidgetUpdate(context: Context) {
        try {
            val widgetIntent = Intent(context, com.example.widget.TaskFlowWidgetProvider::class.java).apply {
                action = "com.example.action.UPDATE_WIDGET"
            }
            context.sendBroadcast(widgetIntent)
        } catch (e: Exception) {
            Log.w(TAG, "Failed broadcasting widget update", e)
        }
    }
}
