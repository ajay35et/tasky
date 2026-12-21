package com.example.data.recurrence

import android.content.Context
import android.util.Log
import com.example.data.model.Task
import com.example.data.repository.TaskRepository
import com.example.receiver.TaskAlarmScheduler
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Single source of truth for repeating task scheduling and deduplication.
 * Every repeating task occupies exactly ONE database row for its entire lifetime.
 */
object RecurrenceHelper {

    private const val TAG = "RecurrenceHelper"
    private const val MAX_ADVANCE_ITERATIONS = 2_000

    fun isRepeating(task: Task): Boolean {
        return !task.isStatic &&
            task.repeatRule.isNotBlank() &&
            !task.repeatRule.equals("NONE", ignoreCase = true)
    }

    fun baseEventTime(task: Task): Long {
        return if (task.hasTime && task.startTime > 0L) task.startTime else task.dueDate
    }

    /**
     * Returns the SAME task (same id, same createdDate) with dueDate / startTime / endTime
     * moved to the next occurrence strictly in the future (> from), preserving time of day
     * and duration. Resets isCompleted = false, isArchived = false, lastReminderTime = 0.
     */
    fun nextOccurrence(task: Task, from: Long = System.currentTimeMillis()): Task {
        if (!isRepeating(task)) {
            return task
        }

        val now = System.currentTimeMillis()
        val interval = task.repeatInterval.coerceAtLeast(1)
        val rule = task.repeatRule.uppercase()

        val initialBase = baseEventTime(task).takeIf { it > 0L } ?: from
        val duration = if (task.hasTime && task.endTime > task.startTime && task.startTime > 0L) {
            task.endTime - task.startTime
        } else {
            0L
        }

        val timeCal = if (task.hasTime && task.startTime > 0L) {
            Calendar.getInstance().apply { timeInMillis = task.startTime }
        } else {
            null
        }
        val targetHour = timeCal?.get(Calendar.HOUR_OF_DAY) ?: 0
        val targetMinute = timeCal?.get(Calendar.MINUTE) ?: 0

        val cal = Calendar.getInstance().apply {
            timeInMillis = initialBase
            set(Calendar.HOUR_OF_DAY, targetHour)
            set(Calendar.MINUTE, targetMinute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // Always advance at least one step past the current occurrence so completing early
        // moves today's task to the next slot instead of leaving it on today.
        stepCalendar(cal, rule, interval)

        // Fast-forward long-past tasks so we never loop thousands of times.
        if (cal.timeInMillis <= from) {
            val daysDiff = TimeUnit.MILLISECONDS.toDays(from - cal.timeInMillis)
            when (rule) {
                "DAILY", "CUSTOM_X_DAYS" -> {
                    val steps = ((daysDiff - 1).coerceAtLeast(0L) / interval).toInt()
                    if (steps > 0) cal.add(Calendar.DAY_OF_YEAR, steps * interval)
                }
                "WEEKLY" -> {
                    val steps = ((daysDiff - 1).coerceAtLeast(0L) / (7L * interval)).toInt()
                    if (steps > 0) cal.add(Calendar.WEEK_OF_YEAR, steps * interval)
                }
                "MONTHLY" -> {
                    val approxMonths = ((daysDiff / 31L) - 1).coerceAtLeast(0L).toInt() / interval
                    if (approxMonths > 0) cal.add(Calendar.MONTH, approxMonths * interval)
                }
                "YEARLY" -> {
                    val approxYears = ((daysDiff / 366L) - 1).coerceAtLeast(0L).toInt() / interval
                    if (approxYears > 0) cal.add(Calendar.YEAR, approxYears * interval)
                }
            }
            // Re-apply clock time after DST-crossing jumps.
            cal.set(Calendar.HOUR_OF_DAY, targetHour)
            cal.set(Calendar.MINUTE, targetMinute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
        }

        // Ensure strictly future (> from) and valid day-of-week rule.
        var iterations = 0
        while (cal.timeInMillis <= from && iterations < MAX_ADVANCE_ITERATIONS) {
            stepCalendar(cal, rule, interval)
            cal.set(Calendar.HOUR_OF_DAY, targetHour)
            cal.set(Calendar.MINUTE, targetMinute)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            iterations++
        }

        val nextDueDayMillis = Calendar.getInstance().apply {
            timeInMillis = cal.timeInMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val nextStartTime = if (task.hasTime) cal.timeInMillis else 0L
        val nextEndTime = if (task.hasTime && task.endTime > 0L) {
            nextStartTime + duration
        } else {
            0L
        }

        return task.copy(
            dueDate = nextDueDayMillis,
            startTime = nextStartTime,
            endTime = nextEndTime,
            isCompleted = false,
            isArchived = false,
            lastReminderTime = 0L,
            updatedDate = now
        )
    }

    /**
     * Checks whether the task's STORED row date falls on [dayCal] (date-only, local timezone).
     * Does NOT expand repeating tasks across future days.
     */
    fun isStoredOnDay(task: Task, dayCal: Calendar): Boolean {
        if (task.isStatic || task.isArchived) return false
        val eventTime = baseEventTime(task)
        if (eventTime <= 0L) return false
        val taskCal = Calendar.getInstance().apply { timeInMillis = eventTime }
        return taskCal.get(Calendar.YEAR) == dayCal.get(Calendar.YEAR) &&
            taskCal.get(Calendar.DAY_OF_YEAR) == dayCal.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * One-time cleanup of legacy duplicate repeating task rows created by old insert-a-copy logic.
     * - Groups repeating non-static tasks by (title, categoryName, repeatRule, repeatInterval,
     *   time-of-day of startTime, description).
     * - Keeps one row per group (uncompleted with nearest future occurrence, or most recent
     *   advanced via [nextOccurrence]).
     * - Deletes completed duplicates and exact same-date/time uncompleted duplicates only.
     * - Never touches one-time tasks (repeatRule == "NONE") or static tasks.
     */
    suspend fun deduplicateRepeatingTasks(
        context: Context,
        repository: TaskRepository,
        alarmScheduler: TaskAlarmScheduler = TaskAlarmScheduler(context)
    ): Int {
        val now = System.currentTimeMillis()
        val allTasks = repository.getAllTasksForBackup()
        val repeating = allTasks.filter { isRepeating(it) }
        if (repeating.isEmpty()) return 0

        data class SeriesKey(
            val title: String,
            val category: String,
            val repeatRule: String,
            val repeatInterval: Int,
            val timeOfDayMinutes: Int,
            val description: String
        )

        val groups = repeating.groupBy { task ->
            val tod = if (task.hasTime && task.startTime > 0L) {
                val c = Calendar.getInstance().apply { timeInMillis = task.startTime }
                c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)
            } else {
                -1
            }
            SeriesKey(
                title = task.title.trim().lowercase(),
                category = task.categoryName.trim().lowercase(),
                repeatRule = task.repeatRule.trim().uppercase(),
                repeatInterval = task.repeatInterval.coerceAtLeast(1),
                timeOfDayMinutes = tod,
                description = task.description.trim().lowercase()
            )
        }

        var mergedDeletedCount = 0
        var groupsTouched = 0

        for ((_, group) in groups) {
            if (group.size <= 1) continue
            groupsTouched++

            val futureActive = group
                .filter { !it.isCompleted && !it.isArchived && baseEventTime(it) > now }
                .minByOrNull { baseEventTime(it) }

            val anyActive = futureActive ?: group
                .filter { !it.isCompleted && !it.isArchived }
                .maxByOrNull { maxOf(it.updatedDate, baseEventTime(it)) }

            val chosenRaw = anyActive ?: group
                .maxByOrNull { maxOf(it.updatedDate, baseEventTime(it)) }!!

            val keeperNeedsAdvance = chosenRaw.isCompleted ||
                chosenRaw.isArchived ||
                baseEventTime(chosenRaw) <= now

            val keeper = if (keeperNeedsAdvance) {
                val advanced = nextOccurrence(chosenRaw, now)
                repository.updateTask(advanced)
                advanced
            } else {
                chosenRaw
            }

            // Ensure keeper's alarm is scheduled if it has a reminder.
            if (keeper.reminderOffsetMinutes >= 0) {
                alarmScheduler.scheduleAlarm(keeper)
            }

            for (other in group) {
                if (other.id == keeper.id) continue
                val isExactCopyOfKeeper = isExactSameSchedule(other, keeper)
                val shouldDelete = other.isCompleted || isExactCopyOfKeeper
                if (shouldDelete) {
                    alarmScheduler.cancelAlarm(other)
                    repository.deleteTask(other)
                    mergedDeletedCount++
                }
            }
        }

        Log.i(
            TAG,
            "Repeating task dedup finished: merged/deleted $mergedDeletedCount duplicate rows across $groupsTouched groups"
        )
        return mergedDeletedCount
    }

    private fun isExactSameSchedule(a: Task, b: Task): Boolean {
        if (a.hasTime != b.hasTime) return false
        val aTime = baseEventTime(a)
        val bTime = baseEventTime(b)
        val calA = Calendar.getInstance().apply { timeInMillis = aTime }
        val calB = Calendar.getInstance().apply { timeInMillis = bTime }
        val sameDate = calA.get(Calendar.YEAR) == calB.get(Calendar.YEAR) &&
            calA.get(Calendar.DAY_OF_YEAR) == calB.get(Calendar.DAY_OF_YEAR)
        if (!sameDate) return false
        return if (a.hasTime) {
            calA.get(Calendar.HOUR_OF_DAY) == calB.get(Calendar.HOUR_OF_DAY) &&
                calA.get(Calendar.MINUTE) == calB.get(Calendar.MINUTE)
        } else {
            true
        }
    }

    private fun stepCalendar(cal: Calendar, rule: String, interval: Int) {
        when (rule) {
            "DAILY" -> cal.add(Calendar.DAY_OF_YEAR, 1)
            "CUSTOM_X_DAYS" -> cal.add(Calendar.DAY_OF_YEAR, interval)
            "WEEKDAYS" -> {
                do {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                } while (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY ||
                    cal.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                )
            }
            "WEEKENDS" -> {
                do {
                    cal.add(Calendar.DAY_OF_YEAR, 1)
                } while (cal.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY &&
                    cal.get(Calendar.DAY_OF_WEEK) != Calendar.SUNDAY
                )
            }
            "WEEKLY" -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            "MONTHLY" -> cal.add(Calendar.MONTH, 1)
            "YEARLY" -> cal.add(Calendar.YEAR, 1)
            else -> cal.add(Calendar.DAY_OF_YEAR, 1)
        }
    }
}
