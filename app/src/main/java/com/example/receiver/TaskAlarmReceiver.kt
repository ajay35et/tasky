package com.example.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.local.TaskDao
import com.example.data.model.ReminderHistory
import com.example.data.model.Task
import com.example.data.preference.MuteStorage
import com.example.data.preference.SnoozeStorage
import com.example.ui.components.renderCategoryIconBitmap
import com.example.ui.overlay.ReminderOverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Calendar

class TaskAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "TaskAlarmReceiver"
        const val ACTION_COMPLETE = "com.example.action.COMPLETE"
        const val ACTION_SNOOZE = "com.example.action.SNOOZE"
        const val ACTION_IGNORE = "com.example.action.IGNORE"
        const val CHANNEL_ID = "taskflow_reminders"
        const val CHANNEL_NAME = "Task Reminders"
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val taskId = intent.getIntExtra("TASK_ID", -1)

        Log.d(TAG, "onReceive action=$action, taskId=$taskId")
        if (taskId == -1) return

        when (action) {
            ACTION_COMPLETE -> handleComplete(context, taskId)
            ACTION_SNOOZE -> {
                val snoozeMinutes = intent.getIntExtra("SNOOZE_MINUTES", 10)
                handleSnooze(context, taskId, snoozeMinutes)
            }
            ACTION_IGNORE -> handleIgnore(context, taskId)
            else -> {
                val title = intent.getStringExtra("TASK_TITLE") ?: "Task Reminder"
                val category = intent.getStringExtra("TASK_CATEGORY") ?: ""
                val vibrate = intent.getBooleanExtra("VIBRATE", true)
                val sound = intent.getStringExtra("TASK_SOUND") ?: "DEFAULT"
                val hasTime = intent.getBooleanExtra("TASK_HAS_TIME", false)
                val startTime = intent.getLongExtra("TASK_START_TIME", System.currentTimeMillis())
                val endTime = intent.getLongExtra("TASK_END_TIME", 0L)
                val isSnooze = intent.getBooleanExtra("IS_SNOOZE", false)

                // A snooze that just fired is no longer pending
                SnoozeStorage.clearSnooze(context, taskId)

                // Check global mute flag FIRST before posting notification, sound, vibration, or overlay
                if (MuteStorage.isMuted(context)) {
                    Log.d(
                        TAG,
                        "Reminders are MUTED; suppressing alert for taskId=$taskId title='$title' (isSnooze=$isSnooze)"
                    )
                    handleMutedAlarm(context, taskId, title)
                    return
                }

                val now = System.currentTimeMillis()
                if (endTime > 0L && now > endTime) {
                    Log.d(
                        TAG,
                        "Alarm EXPIRED for taskId=$taskId (now=$now > endTime=$endTime, isSnooze=$isSnooze). Skipping notification & overlay."
                    )
                    handleExpiredAlarm(context, taskId, title)
                    return
                }

                val attemptCount = SnoozeStorage.recordAttemptOnFire(context, taskId, isSnooze)
                Log.d(
                    TAG,
                    "Firing reminder for taskId=$taskId title='$title' category='$category' endTime=$endTime isSnooze=$isSnooze attemptCount=$attemptCount"
                )
                showNotificationAndOverlay(
                    context = context,
                    taskId = taskId,
                    title = title,
                    category = category,
                    vibrate = vibrate,
                    sound = sound,
                    hasTime = hasTime,
                    startTime = startTime,
                    endTime = endTime,
                    attemptCount = attemptCount
                )
            }
        }
    }

    private fun handleExpiredAlarm(context: Context, taskId: Int, title: String) {
        TaskAlarmScheduler(context).cancelAlarmById(taskId)
        notifyWidgetUpdate(context)

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                db.reminderHistoryDao().insertHistory(
                    ReminderHistory(
                        taskId = taskId,
                        taskTitle = title,
                        actionTaken = "EXPIRED"
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to log EXPIRED history for taskId=$taskId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleMutedAlarm(context: Context, taskId: Int, title: String) {
        notifyWidgetUpdate(context)

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                if (task != null) {
                    taskDao.updateTask(task.copy(lastReminderTime = System.currentTimeMillis()))
                }
                db.reminderHistoryDao().insertHistory(
                    ReminderHistory(
                        taskId = taskId,
                        taskTitle = title,
                        actionTaken = "MISSED_MUTED"
                    )
                )
            } catch (e: Exception) {
                Log.e(TAG, "Failed to log MISSED_MUTED history for taskId=$taskId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun showNotificationAndOverlay(
        context: Context,
        taskId: Int,
        title: String,
        category: String,
        vibrate: Boolean,
        sound: String,
        hasTime: Boolean,
        startTime: Long,
        endTime: Long,
        attemptCount: Int
    ) {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Tasky:AlarmWakeLock")?.apply {
                acquire(4000L)
            }
        } catch (_: Exception) {
            null
        }

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val now = System.currentTimeMillis()

        val isCustomUri = sound.startsWith("content://") || sound.contains("://")
        val soundUri = if (isCustomUri) {
            try {
                Uri.parse(sound)
            } catch (_: Exception) {
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
        } else {
            when (sound) {
                "ALARM" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                "RINGTONE" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                "SILENT" -> null
                else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            }
        }

        val dynamicChannelId = if (isCustomUri) {
            "taskflow_reminders_custom_${sound.hashCode()}"
        } else {
            "taskflow_reminders_${sound.lowercase()}"
        }
        val dynamicChannelName = if (isCustomUri) {
            "Task Reminders (Custom Sound)"
        } else {
            when (sound) {
                "ALARM" -> "Task Reminders (Alarm Sound)"
                "RINGTONE" -> "Task Reminders (Ringtone Sound)"
                "SILENT" -> "Task Reminders (Silent)"
                else -> "Task Reminders (Default Sound)"
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                dynamicChannelId,
                dynamicChannelName,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Tasky Task Reminders - $sound"
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                if (!vibrate) {
                    enableVibration(false)
                    vibrationPattern = null
                } else {
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 500, 250, 500, 250, 500)
                }

                if (sound == "ALARM") {
                    setBypassDnd(true)
                }

                if (sound == "SILENT") {
                    setSound(null, null)
                } else {
                    val audioAttributes = AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .setUsage(
                            if (sound == "ALARM") AudioAttributes.USAGE_ALARM
                            else AudioAttributes.USAGE_NOTIFICATION
                        )
                        .build()
                    setSound(soundUri, audioAttributes)
                }
            }
            notificationManager.createNotificationChannel(channel)
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("TASK_ID", taskId)
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            taskId * 10,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val completeIntent = Intent(context, TaskAlarmReceiver::class.java).apply {
            action = ACTION_COMPLETE
            putExtra("TASK_ID", taskId)
        }
        val completePendingIntent = PendingIntent.getBroadcast(
            context,
            taskId * 10 + 1,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeAllowed = endTime <= 0L || (now + 10 * 60_000L <= endTime)
        val snooze10Intent = Intent(context, TaskAlarmReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra("TASK_ID", taskId)
            putExtra("SNOOZE_MINUTES", 10)
        }
        val snooze10PendingIntent = PendingIntent.getBroadcast(
            context,
            taskId * 10 + 2,
            snooze10Intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val overlayIntent = Intent(context, ReminderOverlayActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
            data = Uri.parse("tasky://overlay/$taskId")
            putExtra("TASK_ID", taskId)
            putExtra("TASK_TITLE", title)
            putExtra("TASK_CATEGORY", category)
            putExtra("TASK_START_TIME", if (hasTime && startTime > 0L) startTime else now)
            putExtra("TASK_END_TIME", endTime)
            putExtra("TASK_HAS_TIME", hasTime)
            putExtra("ATTEMPT_COUNT", attemptCount)
            putExtra("TRIGGER_INSTANCE_ID", now)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            context,
            taskId * 10 + 5,
            overlayIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val largeIconBitmap = try {
            renderCategoryIconBitmap(context, category, 192)
        } catch (e: Exception) {
            Log.w(TAG, "Could not render category large icon", e)
            null
        }

        // Minimal notification: ONLY Task title + Done & Snooze action buttons (no date, time, priority, or extra body text)
        val notificationBuilder = NotificationCompat.Builder(context, dynamicChannelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setColor(0xFFFFD642.toInt())
            .setContentTitle(title)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setAutoCancel(true)
            .addAction(android.R.drawable.checkbox_on_background, "Done", completePendingIntent)

        if (snoozeAllowed) {
            notificationBuilder.addAction(
                android.R.drawable.ic_menu_recent_history,
                "Snooze 10 min",
                snooze10PendingIntent
            )
        }

        if (endTime > 0L && endTime > now) {
            notificationBuilder.setTimeoutAfter(endTime - now)
        }

        if (largeIconBitmap != null) {
            notificationBuilder.setLargeIcon(largeIconBitmap)
        }

        if (vibrate) {
            notificationBuilder.setVibrate(longArrayOf(0, 500, 200, 500))
        }

        if (sound == "SILENT") {
            notificationBuilder.setSound(null)
        } else {
            notificationBuilder.setSound(soundUri)
        }

        notificationManager.notify(taskId, notificationBuilder.build())
        Log.d(
            TAG,
            "Minimal notification posted taskId=$taskId attemptCount=$attemptCount snoozeActionAdded=$snoozeAllowed timeoutAfter=${if (endTime > now) endTime - now else 0}"
        )

        val canOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        if (canOverlay) {
            try {
                context.startActivity(overlayIntent)
                Log.d(TAG, "Started ReminderOverlayActivity directly (canDrawOverlays=true) taskId=$taskId attemptCount=$attemptCount")
            } catch (e: Exception) {
                Log.w(TAG, "Direct startActivity failed for taskId=$taskId; trying fullScreenPendingIntent fallback", e)
                try {
                    fullScreenPendingIntent.send()
                } catch (sendEx: Exception) {
                    Log.e(TAG, "fullScreenPendingIntent fallback failed for taskId=$taskId", sendEx)
                }
            }
        } else {
            Log.d(TAG, "canDrawOverlays=false; relying on fullScreenIntent for taskId=$taskId attemptCount=$attemptCount")
        }

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                if (task != null) {
                    val updatedTask = task.copy(lastReminderTime = System.currentTimeMillis())
                    taskDao.updateTask(updatedTask)
                    Log.d(TAG, "Updated lastReminderTime for taskId=$taskId to ${updatedTask.lastReminderTime}")
                }

                db.reminderHistoryDao().insertHistory(
                    ReminderHistory(
                        taskId = taskId,
                        taskTitle = title,
                        actionTaken = "FIRED"
                    )
                )
                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to update DB/history on alarm fire for taskId=$taskId", e)
            } finally {
                try {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                } catch (_: Exception) {
                }
                pendingResult.finish()
            }
        }
    }

    private fun handleComplete(context: Context, taskId: Int) {
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                if (task != null) {
                    val updatedTask = task.copy(
                        isCompleted = true,
                        updatedDate = System.currentTimeMillis()
                    )
                    taskDao.updateTask(updatedTask)

                    val scheduler = TaskAlarmScheduler(context)
                    scheduler.cancelAlarm(task)

                    db.reminderHistoryDao().insertHistory(
                        ReminderHistory(
                            taskId = taskId,
                            taskTitle = task.title,
                            actionTaken = "COMPLETED"
                        )
                    )

                    if (task.repeatRule != "NONE") {
                        scheduleNextOccurrence(context, taskDao, task)
                    }
                } else {
                    TaskAlarmScheduler(context).cancelAlarmById(taskId)
                }

                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(taskId)
                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error completing taskId=$taskId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleSnooze(context: Context, taskId: Int, minutes: Int) {
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                if (task != null) {
                    val scheduler = TaskAlarmScheduler(context)
                    val snoozeTime = System.currentTimeMillis() + (minutes * 60_000L)
                    val scheduled = scheduler.scheduleSnoozeAlarm(task, snoozeTime)

                    db.reminderHistoryDao().insertHistory(
                        ReminderHistory(
                            taskId = taskId,
                            taskTitle = task.title,
                            actionTaken = if (scheduled) "SNOOZED_$minutes" else "EXPIRED"
                        )
                    )
                    Log.d(TAG, "handleSnooze taskId=$taskId minutes=$minutes scheduled=$scheduled snoozeTime=$snoozeTime")
                }

                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(taskId)
                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error snoozing taskId=$taskId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun handleIgnore(context: Context, taskId: Int) {
        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                if (task != null) {
                    val updatedTask = task.copy(
                        isArchived = true,
                        updatedDate = System.currentTimeMillis()
                    )
                    taskDao.updateTask(updatedTask)

                    val scheduler = TaskAlarmScheduler(context)
                    scheduler.cancelAlarm(updatedTask)

                    db.reminderHistoryDao().insertHistory(
                        ReminderHistory(
                            taskId = taskId,
                            taskTitle = task.title,
                            actionTaken = "IGNORED"
                        )
                    )
                } else {
                    TaskAlarmScheduler(context).cancelAlarmById(taskId)
                }

                val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                notificationManager.cancel(taskId)
                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error ignoring taskId=$taskId", e)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun notifyWidgetUpdate(context: Context) {
        val widgetIntent = Intent(context, com.example.widget.TaskFlowWidgetProvider::class.java).apply {
            action = "com.example.action.UPDATE_WIDGET"
        }
        context.sendBroadcast(widgetIntent)
    }

    private suspend fun scheduleNextOccurrence(context: Context, taskDao: TaskDao, task: Task) {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = task.dueDate
        }
        when (task.repeatRule) {
            "DAILY" -> calendar.add(Calendar.DAY_OF_YEAR, 1)
            "WEEKDAYS" -> {
                do {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                } while (calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                    calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                )
            }
            "WEEKENDS" -> {
                do {
                    calendar.add(Calendar.DAY_OF_YEAR, 1)
                } while (calendar.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY &&
                    calendar.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY
                )
            }
            "WEEKLY" -> calendar.add(Calendar.WEEK_OF_YEAR, 1)
            "MONTHLY" -> calendar.add(Calendar.MONTH, 1)
            "YEARLY" -> calendar.add(Calendar.YEAR, 1)
            "CUSTOM_X_DAYS" -> calendar.add(Calendar.DAY_OF_YEAR, task.repeatInterval)
        }

        val nextDueDate = calendar.timeInMillis
        var nextStartTime = task.startTime
        var nextEndTime = task.endTime

        if (task.hasTime) {
            val timeCal = Calendar.getInstance().apply {
                timeInMillis = task.startTime
            }
            val hour = timeCal.get(Calendar.HOUR_OF_DAY)
            val min = timeCal.get(Calendar.MINUTE)

            calendar.set(Calendar.HOUR_OF_DAY, hour)
            calendar.set(Calendar.MINUTE, min)
            nextStartTime = calendar.timeInMillis

            val duration = (task.endTime - task.startTime).coerceAtLeast(0L)
            nextEndTime = if (task.endTime > 0L) nextStartTime + duration else 0L
        }

        val nextTask = task.copy(
            id = 0,
            dueDate = nextDueDate,
            startTime = nextStartTime,
            endTime = nextEndTime,
            isCompleted = false,
            lastReminderTime = 0L,
            createdDate = System.currentTimeMillis(),
            updatedDate = System.currentTimeMillis()
        )

        val newId = taskDao.insertTask(nextTask)
        val insertedNextTask = nextTask.copy(id = newId.toInt())
        TaskAlarmScheduler(context).scheduleAlarm(insertedNextTask)
    }
}
