package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.local.AppDatabase
import com.example.data.model.ReminderHistory
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.MuteStorage
import com.example.data.preference.SnoozeStorage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.d("BootReceiver", "BootReceiver started. Received broadcast action: $action")
        if (!AppActiveStorage.isActive(context)) {
            Log.d("BootReceiver", "Tasky is inactive/shut down; skipping alarm reschedule on $action")
            return
        }

        val triggerActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            "android.intent.action.TIME_SET",
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )

        if (action in triggerActions) {
            val pendingResult = goAsync()
            val scope = CoroutineScope(Dispatchers.IO)
            scope.launch {
                try {
                    val db = AppDatabase.getDatabase(context, this)
                    val taskDao = db.taskDao()
                    val historyDao = db.reminderHistoryDao()
                    val pendingTasks = taskDao.getPendingAlarms()
                    val activeSnoozes = SnoozeStorage.getAllSnoozes(context)
                    Log.d(
                        "BootReceiver",
                        "Loaded ${pendingTasks.size} pending tasks and ${activeSnoozes.size} persisted snoozes"
                    )

                    val scheduler = TaskAlarmScheduler(context)
                    val now = System.currentTimeMillis()
                    val isMuted = MuteStorage.isMuted(context)
                    var scheduledCount = 0
                    Log.d("BootReceiver", "notificationsMuted=$isMuted")

                    for (task in pendingTasks) {
                        val persistedSnooze = activeSnoozes[task.id] ?: 0L
                        if (persistedSnooze > 0L) {
                            if (task.endTime > 0L && (now > task.endTime || persistedSnooze > task.endTime)) {
                                SnoozeStorage.clearSnooze(context, task.id)
                                SnoozeStorage.clearAttemptCount(context, task.id)
                                historyDao.insertHistory(
                                    ReminderHistory(
                                        taskId = task.id,
                                        taskTitle = task.title,
                                        actionTaken = "EXPIRED"
                                    )
                                )
                                Log.d("BootReceiver", "Expired snooze cleared for task ${task.id}")
                            } else if (isMuted && persistedSnooze <= now) {
                                SnoozeStorage.clearSnooze(context, task.id)
                                historyDao.insertHistory(
                                    ReminderHistory(
                                        taskId = task.id,
                                        taskTitle = task.title,
                                        actionTaken = "MISSED_MUTED"
                                    )
                                )
                            } else {
                                val target = if (persistedSnooze > now) persistedSnooze else now + 1000L
                                if (scheduler.scheduleSnoozeAlarm(task, target)) {
                                    scheduledCount++
                                }
                            }
                        } else {
                            val baseTime = if (task.hasTime) task.startTime else task.dueDate
                            val alarmTimeMillis = baseTime - (task.reminderOffsetMinutes * 60_000L)
                            if (isMuted && task.reminderOffsetMinutes >= 0 && alarmTimeMillis <= now && task.lastReminderTime < alarmTimeMillis) {
                                taskDao.updateTask(task.copy(lastReminderTime = now))
                                historyDao.insertHistory(
                                    ReminderHistory(
                                        taskId = task.id,
                                        taskTitle = task.title,
                                        actionTaken = "MISSED_MUTED"
                                    )
                                )
                            } else {
                                when (scheduler.scheduleAlarm(task)) {
                                    ScheduleResult.SCHEDULED -> scheduledCount++
                                    ScheduleResult.EXPIRED -> {
                                        SnoozeStorage.clearAttemptCount(context, task.id)
                                        historyDao.insertHistory(
                                            ReminderHistory(
                                                taskId = task.id,
                                                taskTitle = task.title,
                                                actionTaken = "EXPIRED"
                                            )
                                        )
                                    }
                                    ScheduleResult.SKIPPED -> Unit
                                }
                            }
                        }
                    }

                    val widgetIntent = Intent(context, com.example.widget.TaskFlowWidgetProvider::class.java).apply {
                        setAction("com.example.action.UPDATE_WIDGET")
                    }
                    context.sendBroadcast(widgetIntent)

                    Log.d("BootReceiver", "Rescheduling completed. Total alarms scheduled: $scheduledCount")
                } catch (e: Exception) {
                    Log.e("BootReceiver", "Error rescheduling alarms in BootReceiver", e)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }
}
