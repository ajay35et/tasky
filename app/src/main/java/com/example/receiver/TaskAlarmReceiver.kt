package com.example.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.data.local.AppDatabase
import com.example.data.model.ReminderHistory
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.MuteStorage
import com.example.data.preference.SnoozeStorage
import com.example.data.recurrence.RecurrenceHelper
import com.example.ui.components.renderCategoryIconBitmap
import com.example.ui.overlay.ReminderOverlayActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TaskAlarmReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "TaskAlarmReceiver"
        const val ACTION_COMPLETE = "com.example.action.COMPLETE"
        const val ACTION_SNOOZE = "com.example.action.SNOOZE"
        const val ACTION_IGNORE = "com.example.action.IGNORE"
        const val CHANNEL_ID = "taskflow_reminders"
        const val CHANNEL_NAME = "Task Reminders"
        const val SILENT_CHANNEL_ID = "taskflow_reminders_silent_dnd"
        const val SILENT_CHANNEL_NAME = "Task Reminders (Silent)"

        fun isDndOrSilentActive(context: Context): Boolean {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val dndActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && notificationManager != null) {
                when (notificationManager.currentInterruptionFilter) {
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY,
                    NotificationManager.INTERRUPTION_FILTER_NONE,
                    NotificationManager.INTERRUPTION_FILTER_ALARMS -> true
                    else -> false
                }
            } else {
                false
            }
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            val ringerSilent = audioManager?.ringerMode == AudioManager.RINGER_MODE_SILENT
            return dndActive || ringerSilent
        }

        private fun ensureSilentChannel(notificationManager: NotificationManager) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    SILENT_CHANNEL_ID,
                    SILENT_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Silent Tasky Task Reminders (DND / Timeout)"
                    lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
                    setSound(null, null)
                    enableVibration(false)
                    vibrationPattern = null
                    setBypassDnd(false)
                }
                notificationManager.createNotificationChannel(channel)
            }
        }

        fun postSilentNotification(
            context: Context,
            taskId: Int,
            title: String,
            category: String? = null,
            endTime: Long = 0L
        ) {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            ensureSilentChannel(notificationManager)

            val now = System.currentTimeMillis()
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

            val completePendingIntent = PendingIntent.getBroadcast(
                context,
                taskId * 10 + 1,
                Intent(context, TaskAlarmReceiver::class.java).apply {
                    action = ACTION_COMPLETE
                    putExtra("TASK_ID", taskId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val snoozeAllowed = endTime <= 0L || (now + 10 * 60_000L <= endTime)
            val snooze10PendingIntent = PendingIntent.getBroadcast(
                context,
                taskId * 10 + 2,
                Intent(context, TaskAlarmReceiver::class.java).apply {
                    action = ACTION_SNOOZE
                    putExtra("TASK_ID", taskId)
                    putExtra("SNOOZE_MINUTES", 10)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val skipPendingIntent = PendingIntent.getBroadcast(
                context,
                taskId * 10 + 3,
                Intent(context, TaskAlarmReceiver::class.java).apply {
                    action = ACTION_IGNORE
                    putExtra("TASK_ID", taskId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val largeIconBitmap = try {
                renderCategoryIconBitmap(context, category ?: "", 192)
            } catch (e: Exception) {
                Log.w(TAG, "Could not render category large icon for silent notification", e)
                null
            }

            val builder = NotificationCompat.Builder(context, SILENT_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setColor(0xFFFFD642.toInt())
                .setContentTitle(title)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setSilent(true)
                .setOnlyAlertOnce(true)
                .setDefaults(0)
                .setSound(null)
                .setVibrate(null)
                .setContentIntent(openAppPendingIntent)
                .setAutoCancel(true)
                .addAction(android.R.drawable.checkbox_on_background, "Done", completePendingIntent)

            if (snoozeAllowed) {
                builder.addAction(
                    android.R.drawable.ic_menu_recent_history,
                    "Snooze 10 min",
                    snooze10PendingIntent
                )
            }

            builder.addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Skip",
                skipPendingIntent
            )

            if (endTime > 0L && endTime > now) {
                builder.setTimeoutAfter(endTime - now)
            }

            if (largeIconBitmap != null) {
                builder.setLargeIcon(largeIconBitmap)
            }

            notificationManager.notify(taskId, builder.build())
            Log.d(TAG, "Posted silent shade notification for taskId=$taskId")
        }
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        val taskId = intent.getIntExtra("TASK_ID", -1)

        Log.d(TAG, "onReceive action=$action, taskId=$taskId")
        if (!AppActiveStorage.isActive(context)) {
            Log.d(TAG, "Tasky is inactive/shut down; ignoring alarm receiver action=$action taskId=$taskId")
            return
        }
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

                // Race guard: do not re-post if the user already answered this task moments ago.
                if (TaskAlarmScheduler.wasRecentlyAnswered(context, taskId, now = now)) {
                    Log.d(TAG, "Suppressing late alarm for recently-answered taskId=$taskId")
                    TaskAlarmScheduler.cancelTaskNotification(context, taskId)
                    return
                }

                fireIfStillValid(
                    context = context,
                    taskId = taskId,
                    fallbackTitle = title,
                    category = category,
                    vibrate = vibrate,
                    sound = sound,
                    hasTime = hasTime,
                    startTime = startTime,
                    endTime = endTime,
                    isSnooze = isSnooze
                )
            }
        }
    }

    private fun fireIfStillValid(
        context: Context,
        taskId: Int,
        fallbackTitle: String,
        category: String,
        vibrate: Boolean,
        sound: String,
        hasTime: Boolean,
        startTime: Long,
        endTime: Long,
        isSnooze: Boolean
    ) {
        val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = try {
            powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Tasky:AlarmWakeLock")?.apply {
                acquire(5000L)
            }
        } catch (_: Exception) {
            null
        }

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val now = System.currentTimeMillis()
                if (TaskAlarmScheduler.wasRecentlyAnswered(context, taskId, now = now)) {
                    Log.d(TAG, "Race guard suppressed alarm for taskId=$taskId")
                    TaskAlarmScheduler.cancelTaskNotification(context, taskId)
                    return@launch
                }

                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                if (task == null || task.isCompleted || task.isArchived || task.isStatic) {
                    Log.d(TAG, "Skipping alarm for missing/completed/archived/static taskId=$taskId")
                    TaskAlarmScheduler.cancelTaskNotification(context, taskId)
                    return@launch
                }

                // If task was already rescheduled into the future (e.g. repeating task advanced or postponed), skip.
                if (!isSnooze && task.reminderOffsetMinutes >= 0) {
                    val base = RecurrenceHelper.baseEventTime(task)
                    val scheduledTrigger = base - (task.reminderOffsetMinutes * 60_000L)
                    if (scheduledTrigger > now + 60_000L) {
                        Log.d(
                            TAG,
                            "Skipping stale alarm for rescheduled taskId=$taskId (nextTrigger=$scheduledTrigger, now=$now)"
                        )
                        TaskAlarmScheduler.cancelTaskNotification(context, taskId)
                        return@launch
                    }
                }

                val effectiveTitle = task.title.ifBlank { fallbackTitle }
                val effectiveCategory = task.categoryName.ifBlank { category }
                val effectiveEndTime = if (task.endTime > 0L) task.endTime else endTime
                val effectiveStartTime = if (task.hasTime && task.startTime > 0L) task.startTime else startTime
                val attemptCount = SnoozeStorage.recordAttemptOnFire(context, taskId, isSnooze)

                Log.d(
                    TAG,
                    "Firing reminder for taskId=$taskId title='$effectiveTitle' category='$effectiveCategory' endTime=$effectiveEndTime isSnooze=$isSnooze attemptCount=$attemptCount"
                )

                // Re-check answered flag right before posting to minimize race window.
                if (TaskAlarmScheduler.wasRecentlyAnswered(context, taskId)) {
                    TaskAlarmScheduler.cancelTaskNotification(context, taskId)
                    return@launch
                }

                val isDaily = !task.isStatic && task.repeatRule.equals("DAILY", ignoreCase = true)

                showNotificationAndOverlay(
                    context = context,
                    taskId = taskId,
                    title = effectiveTitle,
                    category = effectiveCategory,
                    vibrate = vibrate,
                    sound = sound,
                    hasTime = hasTime,
                    startTime = effectiveStartTime,
                    endTime = effectiveEndTime,
                    attemptCount = attemptCount,
                    isDaily = isDaily
                )

                val updatedTask = task.copy(lastReminderTime = System.currentTimeMillis())
                taskDao.updateTask(updatedTask)
                db.reminderHistoryDao().insertHistory(
                    ReminderHistory(
                        taskId = taskId,
                        taskTitle = effectiveTitle,
                        actionTaken = "FIRED"
                    )
                )
                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fire/log alarm for taskId=$taskId", e)
            } finally {
                try {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                } catch (_: Exception) {
                }
                pendingResult.finish()
            }
        }
    }

    private fun handleExpiredAlarm(context: Context, taskId: Int, title: String) {
        TaskAlarmScheduler.cancelTaskNotification(context, taskId)
        TaskAlarmScheduler.markTaskAnswered(context, taskId)
        TaskAlarmScheduler(context).cancelAlarmById(taskId)
        notifyWidgetUpdate(context)

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                db.reminderHistoryDao().insertHistory(
                    ReminderHistory(
                        taskId = taskId,
                        taskTitle = task?.title ?: title,
                        actionTaken = "MISSED"
                    )
                )
                if (task != null && !task.isStatic && RecurrenceHelper.isRepeating(task)) {
                    val nextTask = RecurrenceHelper.nextOccurrence(task, System.currentTimeMillis())
                    taskDao.updateTask(nextTask)
                    TaskAlarmScheduler(context).scheduleAlarm(nextTask)
                }
                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to handle expired alarm for taskId=$taskId", e)
            } finally {
                TaskAlarmScheduler.cancelTaskNotification(context, taskId)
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
        attemptCount: Int,
        isDaily: Boolean
    ) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val now = System.currentTimeMillis()
        val isDndActive = isDndOrSilentActive(context)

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

        val dynamicChannelId = if (isDndActive) {
            SILENT_CHANNEL_ID
        } else if (isCustomUri) {
            "taskflow_reminders_custom_${sound.hashCode()}"
        } else {
            "taskflow_reminders_${sound.lowercase()}"
        }
        val dynamicChannelName = if (isDndActive) {
            SILENT_CHANNEL_NAME
        } else if (isCustomUri) {
            "Task Reminders (Custom Sound)"
        } else {
            when (sound) {
                "ALARM" -> "Task Reminders (Alarm Sound)"
                "RINGTONE" -> "Task Reminders (Ringtone Sound)"
                "SILENT" -> "Task Reminders (Silent)"
                else -> "Task Reminders (Default Sound)"
            }
        }

        if (isDndActive) {
            ensureSilentChannel(notificationManager)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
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

        val skipIntent = Intent(context, TaskAlarmReceiver::class.java).apply {
            action = ACTION_IGNORE
            putExtra("TASK_ID", taskId)
        }
        val skipPendingIntent = PendingIntent.getBroadcast(
            context,
            taskId * 10 + 3,
            skipIntent,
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
            putExtra("IS_DAILY", isDaily)
            putExtra("DND_ACTIVE", isDndActive)
            putExtra("TASK_SOUND", sound)
            putExtra("VIBRATE", vibrate)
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
            .setPriority(if (isDndActive) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (isDndActive) NotificationCompat.CATEGORY_REMINDER else NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppPendingIntent)
            .setAutoCancel(true)
            .addAction(android.R.drawable.checkbox_on_background, "Done", completePendingIntent)

        // Skip full-screen takeover for daily recurring reminders; keep it only for non-daily/one-time alarms.
        if (!isDaily) {
            notificationBuilder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        if (snoozeAllowed) {
            notificationBuilder.addAction(
                android.R.drawable.ic_menu_recent_history,
                "Snooze 10 min",
                snooze10PendingIntent
            )
        }

        notificationBuilder.addAction(
            android.R.drawable.ic_menu_close_clear_cancel,
            "Skip",
            skipPendingIntent
        )

        if (endTime > 0L && endTime > now) {
            notificationBuilder.setTimeoutAfter(endTime - now)
        }

        if (largeIconBitmap != null) {
            notificationBuilder.setLargeIcon(largeIconBitmap)
        }

        if (isDndActive) {
            notificationBuilder
                .setSilent(true)
                .setDefaults(0)
                .setSound(null)
                .setVibrate(null)
        } else {
            if (vibrate) {
                notificationBuilder.setVibrate(longArrayOf(0, 500, 200, 500))
            }

            if (sound == "SILENT") {
                notificationBuilder.setSound(null)
            } else {
                notificationBuilder.setSound(soundUri)
            }
        }

        notificationManager.notify(taskId, notificationBuilder.build())
        Log.d(
            TAG,
            "Minimal notification posted taskId=$taskId isDaily=$isDaily dndActive=$isDndActive attemptCount=$attemptCount snoozeActionAdded=$snoozeAllowed timeoutAfter=${if (endTime > now) endTime - now else 0}"
        )

        if (isDaily) {
            Log.d(TAG, "Skipping full-screen overlay for daily reminder taskId=$taskId (notification posted only)")
            return
        }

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
    }

    private fun handleComplete(context: Context, taskId: Int) {
        TaskAlarmScheduler.cancelTaskNotification(context, taskId)
        TaskAlarmScheduler.markTaskAnswered(context, taskId)

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                val scheduler = TaskAlarmScheduler(context)
                if (task != null) {
                    db.reminderHistoryDao().insertHistory(
                        ReminderHistory(
                            taskId = taskId,
                            taskTitle = task.title,
                            actionTaken = "COMPLETED"
                        )
                    )

                    if (!task.isStatic && RecurrenceHelper.isRepeating(task)) {
                        val nextTask = RecurrenceHelper.nextOccurrence(task, System.currentTimeMillis())
                        taskDao.updateTask(nextTask)
                        scheduler.scheduleAlarm(nextTask)
                    } else {
                        val updatedTask = task.copy(
                            isCompleted = true,
                            updatedDate = System.currentTimeMillis()
                        )
                        taskDao.updateTask(updatedTask)
                        scheduler.cancelAlarm(updatedTask)
                    }
                } else {
                    scheduler.cancelAlarmById(taskId)
                }

                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error completing taskId=$taskId", e)
            } finally {
                TaskAlarmScheduler.cancelTaskNotification(context, taskId)
                pendingResult.finish()
            }
        }
    }

    private fun handleSnooze(context: Context, taskId: Int, minutes: Int) {
        TaskAlarmScheduler.cancelTaskNotification(context, taskId)
        TaskAlarmScheduler.markTaskAnswered(context, taskId)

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
                            actionTaken = if (scheduled) "SNOOZED_$minutes" else "MISSED"
                        )
                    )
                    Log.d(TAG, "handleSnooze taskId=$taskId minutes=$minutes scheduled=$scheduled snoozeTime=$snoozeTime")
                }

                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error snoozing taskId=$taskId", e)
            } finally {
                TaskAlarmScheduler.cancelTaskNotification(context, taskId)
                pendingResult.finish()
            }
        }
    }

    private fun handleIgnore(context: Context, taskId: Int) {
        TaskAlarmScheduler.cancelTaskNotification(context, taskId)
        TaskAlarmScheduler.markTaskAnswered(context, taskId)

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val taskDao = db.taskDao()
                val task = taskDao.getTaskById(taskId)
                val scheduler = TaskAlarmScheduler(context)
                if (task != null) {
                    db.reminderHistoryDao().insertHistory(
                        ReminderHistory(
                            taskId = taskId,
                            taskTitle = task.title,
                            actionTaken = "SKIPPED"
                        )
                    )

                    if (!task.isStatic && RecurrenceHelper.isRepeating(task)) {
                        val nextTask = RecurrenceHelper.nextOccurrence(task, System.currentTimeMillis())
                        taskDao.updateTask(nextTask)
                        scheduler.scheduleAlarm(nextTask)
                    } else {
                        val updatedTask = task.copy(
                            isArchived = true,
                            updatedDate = System.currentTimeMillis()
                        )
                        taskDao.updateTask(updatedTask)
                        scheduler.cancelAlarm(updatedTask)
                    }
                } else {
                    scheduler.cancelAlarmById(taskId)
                }

                notifyWidgetUpdate(context)
            } catch (e: Exception) {
                Log.e(TAG, "Error ignoring/skipping taskId=$taskId", e)
            } finally {
                TaskAlarmScheduler.cancelTaskNotification(context, taskId)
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
}
