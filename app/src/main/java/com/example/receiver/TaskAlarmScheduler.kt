package com.example.receiver

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.example.data.model.Task
import com.example.data.preference.SnoozeStorage

enum class ScheduleResult {
    SCHEDULED,
    SKIPPED,
    EXPIRED
}

class TaskAlarmScheduler(private val context: Context) {

    companion object {
        private const val TAG = "TaskAlarmScheduler"
        private const val ALARM_REQUEST_BASE = 100_000
        const val ACTION_CLOSE_OVERLAY = "com.example.action.CLOSE_OVERLAY"
        const val EXTRA_CLOSE_ALL = "CLOSE_ALL"
    }

    private val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    fun scheduleAlarm(task: Task): ScheduleResult {
        // Clear any prior alarm, snooze, notification, and open overlay for this task before scheduling
        cancelAlarm(task)

        if (task.isCompleted || task.isArchived || task.reminderOffsetMinutes < 0) {
            Log.d(
                TAG,
                "Skipping alarm for task ${task.id} (${task.title}): completed=${task.isCompleted}, archived=${task.isArchived}, offset=${task.reminderOffsetMinutes}"
            )
            return ScheduleResult.SKIPPED
        }

        val now = System.currentTimeMillis()
        // Hard stop when endTime > 0 and already passed
        if (task.endTime > 0L && now > task.endTime) {
            Log.d(
                TAG,
                "Task ${task.id} (${task.title}) expired before scheduling: now=$now > endTime=${task.endTime}"
            )
            return ScheduleResult.EXPIRED
        }

        val baseTime = if (task.hasTime) task.startTime else task.dueDate
        val alarmTimeMillis = baseTime - (task.reminderOffsetMinutes * 60_000L)

        if (alarmTimeMillis <= now) {
            val withinEndTime = task.endTime <= 0L || now <= task.endTime
            if (!withinEndTime) {
                Log.d(
                    TAG,
                    "Missed alarm for task ${task.id} expired past endTime=${task.endTime}. Not firing."
                )
                return ScheduleResult.EXPIRED
            }
            if (task.lastReminderTime < alarmTimeMillis) {
                val immediateTime = now + 1000L
                Log.d(
                    TAG,
                    "Missed alarm for task ${task.id} (scheduled=$alarmTimeMillis, last=${task.lastReminderTime}, endTime=${task.endTime}). Triggering at $immediateTime"
                )
                scheduleAlarmAtTime(task, immediateTime, isSnooze = false)
                return ScheduleResult.SCHEDULED
            } else {
                Log.d(
                    TAG,
                    "Alarm for task ${task.id} is in the past and already fired (last=${task.lastReminderTime}). Skipping."
                )
                return ScheduleResult.SKIPPED
            }
        }

        scheduleAlarmAtTime(task, alarmTimeMillis, isSnooze = false)
        return ScheduleResult.SCHEDULED
    }

    fun scheduleSnoozeAlarm(task: Task, snoozeTimeMillis: Long): Boolean {
        cancelAlarmOnlyAndNotifications(task.id)

        if (task.isCompleted || task.isArchived) {
            SnoozeStorage.clearSnooze(context, task.id)
            SnoozeStorage.clearAttemptCount(context, task.id)
            return false
        }

        val now = System.currentTimeMillis()
        if (task.endTime > 0L && (now > task.endTime || snoozeTimeMillis > task.endTime)) {
            SnoozeStorage.clearSnooze(context, task.id)
            SnoozeStorage.clearAttemptCount(context, task.id)
            Log.d(
                TAG,
                "Snooze blocked for task ${task.id}: snoozeTime=$snoozeTimeMillis exceeds endTime=${task.endTime}"
            )
            return false
        }

        if (SnoozeStorage.getAttemptCount(context, task.id) < 1) {
            SnoozeStorage.setAttemptCount(context, task.id, 1)
        }
        SnoozeStorage.saveSnooze(context, task.id, snoozeTimeMillis)
        scheduleAlarmAtTime(task, snoozeTimeMillis, isSnooze = true)
        return true
    }

    private fun scheduleAlarmAtTime(task: Task, alarmTimeMillis: Long, isSnooze: Boolean) {
        val intent = Intent(context, TaskAlarmReceiver::class.java).apply {
            putExtra("TASK_ID", task.id)
            putExtra("TASK_TITLE", task.title)
            putExtra("TASK_DESC", task.description)
            putExtra("TASK_PRIORITY", task.priority)
            putExtra("TASK_CATEGORY", task.categoryName)
            putExtra("VIBRATE", task.vibrationEnabled)
            putExtra("TASK_SOUND", task.customSound)
            putExtra("TASK_DUE_DATE", task.dueDate)
            putExtra("TASK_HAS_TIME", task.hasTime)
            putExtra("TASK_START_TIME", task.startTime)
            putExtra("TASK_END_TIME", task.endTime)
            putExtra("IS_SNOOZE", isSnooze)
        }

        val requestCode = ALARM_REQUEST_BASE + task.id
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        var apiUsed = "unknown"
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val canExact = alarmManager.canScheduleExactAlarms()
                if (canExact) {
                    alarmManager.setExactAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        alarmTimeMillis,
                        pendingIntent
                    )
                    apiUsed = "setExactAndAllowWhileIdle (API 31+, canScheduleExactAlarms=true)"
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        alarmTimeMillis,
                        pendingIntent
                    )
                    apiUsed = "setAndAllowWhileIdle FALLBACK (API 31+, canScheduleExactAlarms=false)"
                    Log.w(TAG, "Exact alarm permission missing for task ${task.id}; using inexact fallback.")
                }
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    alarmTimeMillis,
                    pendingIntent
                )
                apiUsed = "setExactAndAllowWhileIdle (API 23-30)"
            } else {
                alarmManager.setExact(
                    AlarmManager.RTC_WAKEUP,
                    alarmTimeMillis,
                    pendingIntent
                )
                apiUsed = "setExact (API < 23)"
            }
        } catch (e: SecurityException) {
            apiUsed = "setAndAllowWhileIdle (SecurityException fallback)"
            Log.e(TAG, "SecurityException scheduling exact alarm for task ${task.id}", e)
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                alarmTimeMillis,
                pendingIntent
            )
        }

        Log.d(
            TAG,
            "Scheduled task=${task.id} ('${task.title}') trigger=$alarmTimeMillis endTime=${task.endTime} " +
                "isSnooze=$isSnooze reqCode=$requestCode api=$apiUsed"
        )
    }

    fun cancelAlarm(task: Task) {
        cancelAlarmById(task.id)
    }

    fun cancelAlarmById(taskId: Int) {
        SnoozeStorage.clearSnooze(context, taskId)
        SnoozeStorage.clearAttemptCount(context, taskId)
        cancelAlarmOnlyAndNotifications(taskId)
    }

    private fun cancelAlarmOnlyAndNotifications(taskId: Int) {
        val intent = Intent(context, TaskAlarmReceiver::class.java)
        for (reqCode in listOf(ALARM_REQUEST_BASE + taskId, taskId)) {
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
                Log.d(TAG, "Cancelled alarm for task=$taskId (requestCode=$reqCode)")
            }
        }

        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.cancel(taskId)
        } catch (_: Exception) {
        }

        try {
            val closeIntent = Intent(ACTION_CLOSE_OVERLAY).apply {
                setPackage(context.packageName)
                putExtra("TASK_ID", taskId)
            }
            context.sendBroadcast(closeIntent)
        } catch (_: Exception) {
        }
    }
}
