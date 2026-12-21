package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.AppDatabase
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.MuteStorage
import com.example.data.preference.SnoozeStorage
import com.example.data.recurrence.RecurrenceHelper
import com.example.ui.findNextReminder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class TaskFlowWidgetProvider : AppWidgetProvider() {

    private val scope = CoroutineScope(Dispatchers.IO)

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        Log.d("TaskFlowWidgetProvider", "onUpdate called")
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.task_widget)

        // Set date
        val df = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        views.setTextViewText(R.id.widget_date, df.format(Calendar.getInstance().time))

        // Quick add launch intent
        val quickAddIntent = Intent(context, MainActivity::class.java).apply {
            action = "com.example.action.QUICK_ADD"
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val quickAddPendingIntent = PendingIntent.getActivity(
            context,
            100,
            quickAddIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_quick_add_container, quickAddPendingIntent)

        // Query Today's Tasks & Next Reminders on a background coroutine
        scope.launch {
            try {
                val db = AppDatabase.getDatabase(context, this)
                val allTasks = db.taskDao().getAllTasks().first()

                val todayCal = Calendar.getInstance()
                val todayStart = todayCal.apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis

                val todayEnd = todayCal.apply {
                    set(Calendar.HOUR_OF_DAY, 23)
                    set(Calendar.MINUTE, 59)
                    set(Calendar.SECOND, 59)
                    set(Calendar.MILLISECOND, 999)
                }.timeInMillis

                val todayTasks = allTasks.filter {
                    !it.isStatic && !it.isArchived && RecurrenceHelper.isStoredOnDay(it, Calendar.getInstance())
                }
                val repeatingIds = allTasks.filter { RecurrenceHelper.isRepeating(it) }.map { it.id }.toSet()
                val historyTodayDone = db.reminderHistoryDao().getAllHistoryList()
                    .filter {
                        it.actionTaken == "COMPLETED" &&
                            it.triggeredTime in todayStart..todayEnd &&
                            it.taskId in repeatingIds
                    }
                    .map { it.taskId }
                    .toSet()
                    .size

                val completed = todayTasks.count { !RecurrenceHelper.isRepeating(it) && it.isCompleted } + historyTodayDone
                val pending = todayTasks.count { !it.isCompleted }
                val total = completed + pending

                val progressText = if (total == 0) {
                    context.getString(R.string.no_reminders_calm)
                } else {
                    "Today: $completed/$total done (${(completed * 100) / total}%)"
                }
                views.setTextViewText(R.id.widget_progress, progressText)

                // Next upcoming alarm (snooze-aware, repeating-aware, excludes static/completed/archived)
                val currentTime = System.currentTimeMillis()
                val snoozes = SnoozeStorage.getAllSnoozes(context)
                val nextInfo = findNextReminder(allTasks, snoozes, currentTime)

                val isActive = AppActiveStorage.isActive(context)
                val isMuted = MuteStorage.isMuted(context)
                val nextReminderText = if (!isActive) {
                    "Tasky is inactive"
                } else if (isMuted) {
                    "Reminders muted"
                } else if (nextInfo != null) {
                    val timeFormat = SimpleDateFormat("h:mm a", Locale.getDefault())
                    val prefix = if (nextInfo.isSnoozed) "Snoozed" else "Next"
                    "$prefix: ${nextInfo.task.title} at ${timeFormat.format(nextInfo.triggerTimeMillis)}"
                } else {
                    context.getString(R.string.all_caught_up)
                }
                views.setTextViewText(R.id.widget_next_reminder, nextReminderText)

                // Update App Widget
                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                Log.e("TaskFlowWidgetProvider", "Failed to update widget background data", e)
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Force update when db changes
        if (intent.action == "com.example.action.UPDATE_WIDGET") {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisAppWidget = ComponentName(context.packageName, TaskFlowWidgetProvider::class.java.name)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisAppWidget)
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }
}
