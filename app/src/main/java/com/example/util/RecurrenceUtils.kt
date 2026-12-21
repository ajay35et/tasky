package com.example.util

import com.example.data.model.Task
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Shared recurrence calculations used by Home (Next reminder), Calendar (timeline & dots),
 * Widget, and App Activate re-sync so every surface agrees on repeating occurrences.
 */
object RecurrenceUtils {

    private const val MAX_SEARCH_ITERATIONS = 400

    fun isRepeating(task: Task): Boolean {
        return !task.isStatic && task.repeatRule != "NONE" && task.repeatRule.isNotBlank()
    }

    fun repeatLabel(repeatRule: String, repeatInterval: Int = 1): String {
        val interval = repeatInterval.coerceAtLeast(1)
        return when (repeatRule.uppercase()) {
            "DAILY" -> if (interval == 1) "Repeats daily" else "Repeats every $interval days"
            "WEEKDAYS" -> "Repeats weekdays"
            "WEEKENDS" -> "Repeats weekends"
            "WEEKLY" -> if (interval == 1) "Repeats weekly" else "Repeats every $interval weeks"
            "MONTHLY" -> if (interval == 1) "Repeats monthly" else "Repeats every $interval months"
            "YEARLY" -> if (interval == 1) "Repeats yearly" else "Repeats every $interval years"
            "CUSTOM_X_DAYS" -> if (interval == 1) "Repeats daily" else "Repeats every $interval days"
            else -> ""
        }
    }

    /**
     * Returns the base event timestamp (start of day or specific time) for a task.
     */
    fun baseEventTime(task: Task): Long {
        return if (task.hasTime && task.startTime > 0L) task.startTime else task.dueDate
    }

    /**
     * Computes the next future occurrence timestamp (>= now) for a non-static task.
     * - For one-time tasks: returns its trigger timestamp if >= now, otherwise null.
     * - For repeating tasks: advances occurrence-by-occurrence from the task's base timestamp
     *   until finding the first occurrence >= now.
     */
    fun nextOccurrenceFromNow(task: Task, now: Long = System.currentTimeMillis()): Long? {
        if (task.isStatic || task.isCompleted || task.isArchived) return null
        val base = baseEventTime(task)
        if (base <= 0L) return null

        val offsetMillis = if (task.reminderOffsetMinutes >= 0) {
            task.reminderOffsetMinutes * 60_000L
        } else {
            0L
        }

        if (!isRepeating(task)) {
            val trigger = if (task.reminderOffsetMinutes >= 0) base - offsetMillis else base
            return if (trigger >= now || base >= now) base else null
        }

        val cal = Calendar.getInstance().apply { timeInMillis = base }
        val interval = task.repeatInterval.coerceAtLeast(1)

        // Check if current base itself is still in the future (or reminder hasn't fired yet).
        val baseTrigger = if (task.reminderOffsetMinutes >= 0) base - offsetMillis else base
        if (base >= now && baseTrigger >= now) {
            return base
        }

        // Jump forward efficiently for long-past daily/weekly tasks to stay well under iteration cap.
        if (base < now) {
            val daysDiff = TimeUnit.MILLISECONDS.toDays(now - base)
            when (task.repeatRule.uppercase()) {
                "DAILY" -> {
                    val steps = ((daysDiff - 1).coerceAtLeast(0L) / interval).toInt()
                    if (steps > 0) cal.add(Calendar.DAY_OF_YEAR, steps * interval)
                }
                "CUSTOM_X_DAYS" -> {
                    val steps = ((daysDiff - 1).coerceAtLeast(0L) / interval).toInt()
                    if (steps > 0) cal.add(Calendar.DAY_OF_YEAR, steps * interval)
                }
                "WEEKLY" -> {
                    val weekSpan = 7L * interval
                    val steps = ((daysDiff - 1).coerceAtLeast(0L) / weekSpan).toInt()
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
        }

        for (i in 0 until MAX_SEARCH_ITERATIONS) {
            val candidate = cal.timeInMillis
            val trigger = if (task.reminderOffsetMinutes >= 0) candidate - offsetMillis else candidate
            if (candidate >= now && trigger >= now && matchesDayRule(task, cal)) {
                return candidate
            }
            stepCalendar(cal, task.repeatRule, interval)
        }
        return null
    }

    /**
     * Computes the exact next reminder trigger timestamp (eventTime - offsetMinutes) >= now.
     */
    fun nextReminderTriggerFromNow(task: Task, now: Long = System.currentTimeMillis()): Long? {
        if (task.isStatic || task.isCompleted || task.isArchived || task.reminderOffsetMinutes < 0) return null
        val occurrence = nextOccurrenceFromNow(task, now) ?: return null
        val trigger = occurrence - (task.reminderOffsetMinutes * 60_000L)
        return if (trigger >= now) trigger else occurrence
    }

    /**
     * Returns true if the given task occurs on `dayCal` (date-only comparison, local timezone).
     * Never returns true for static tasks.
     */
    fun taskOccursOnDay(task: Task, dayCal: Calendar): Boolean {
        if (task.isStatic || task.isArchived) return false

        val targetDay = startOfDay(dayCal)
        val baseTime = baseEventTime(task)
        if (baseTime <= 0L) return false
        val baseDay = startOfDay(Calendar.getInstance().apply { timeInMillis = baseTime })

        if (isSameDay(baseDay, targetDay)) return true
        if (!isRepeating(task)) return false
        if (targetDay.before(baseDay)) return false

        val interval = task.repeatInterval.coerceAtLeast(1)
        val diffDays = daysBetween(baseDay, targetDay)

        return when (task.repeatRule.uppercase()) {
            "DAILY" -> diffDays % interval == 0L
            "CUSTOM_X_DAYS" -> diffDays % interval == 0L
            "WEEKDAYS" -> {
                val dow = targetDay.get(Calendar.DAY_OF_WEEK)
                dow != Calendar.SATURDAY && dow != Calendar.SUNDAY
            }
            "WEEKENDS" -> {
                val dow = targetDay.get(Calendar.DAY_OF_WEEK)
                dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
            }
            "WEEKLY" -> {
                targetDay.get(Calendar.DAY_OF_WEEK) == baseDay.get(Calendar.DAY_OF_WEEK) &&
                    diffDays % (7L * interval) == 0L
            }
            "MONTHLY" -> {
                val monthsDiff = (targetDay.get(Calendar.YEAR) - baseDay.get(Calendar.YEAR)) * 12 +
                    (targetDay.get(Calendar.MONTH) - baseDay.get(Calendar.MONTH))
                if (monthsDiff <= 0 || monthsDiff % interval != 0) {
                    false
                } else {
                    val baseDom = baseDay.get(Calendar.DAY_OF_MONTH)
                    val maxDom = targetDay.getActualMaximum(Calendar.DAY_OF_MONTH)
                    targetDay.get(Calendar.DAY_OF_MONTH) == minOf(baseDom, maxDom)
                }
            }
            "YEARLY" -> {
                val yearsDiff = targetDay.get(Calendar.YEAR) - baseDay.get(Calendar.YEAR)
                if (yearsDiff <= 0 || yearsDiff % interval != 0) {
                    false
                } else {
                    targetDay.get(Calendar.MONTH) == baseDay.get(Calendar.MONTH) &&
                        targetDay.get(Calendar.DAY_OF_MONTH) == minOf(
                            baseDay.get(Calendar.DAY_OF_MONTH),
                            targetDay.getActualMaximum(Calendar.DAY_OF_MONTH)
                        )
                }
            }
            else -> false
        }
    }

    /**
     * Advances a repeating task's dueDate/startTime/endTime to its next future occurrence from now.
     * Preserves duration (endTime - startTime) and original clock time.
     */
    fun advanceTaskToNextFutureOccurrence(task: Task, now: Long = System.currentTimeMillis()): Task? {
        if (!isRepeating(task)) return null
        val nextOcc = nextOccurrenceFromNow(task, now) ?: return null
        val base = baseEventTime(task)
        if (nextOcc == base) return task

        val duration = if (task.hasTime && task.endTime > task.startTime && task.startTime > 0L) {
            task.endTime - task.startTime
        } else {
            0L
        }
        val nextDueDay = startOfDay(Calendar.getInstance().apply { timeInMillis = nextOcc }).timeInMillis
        return if (task.hasTime) {
            task.copy(
                dueDate = nextDueDay,
                startTime = nextOcc,
                endTime = if (duration > 0L) nextOcc + duration else nextOcc + 30 * 60_000L,
                updatedDate = now
            )
        } else {
            task.copy(
                dueDate = nextDueDay,
                updatedDate = now
            )
        }
    }

    private fun matchesDayRule(task: Task, cal: Calendar): Boolean {
        return when (task.repeatRule.uppercase()) {
            "WEEKDAYS" -> {
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                dow != Calendar.SATURDAY && dow != Calendar.SUNDAY
            }
            "WEEKENDS" -> {
                val dow = cal.get(Calendar.DAY_OF_WEEK)
                dow == Calendar.SATURDAY || dow == Calendar.SUNDAY
            }
            else -> true
        }
    }

    private fun stepCalendar(cal: Calendar, rule: String, interval: Int) {
        when (rule.uppercase()) {
            "DAILY" -> cal.add(Calendar.DAY_OF_YEAR, interval)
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
            "WEEKLY" -> cal.add(Calendar.WEEK_OF_YEAR, interval)
            "MONTHLY" -> cal.add(Calendar.MONTH, interval)
            "YEARLY" -> cal.add(Calendar.YEAR, interval)
            else -> cal.add(Calendar.DAY_OF_YEAR, 1)
        }
    }

    fun startOfDay(cal: Calendar): Calendar {
        return (cal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun isSameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }

    fun isBeforeToday(cal: Calendar): Boolean {
        val today = startOfDay(Calendar.getInstance())
        return startOfDay(cal).before(today)
    }

    private fun daysBetween(startDay: Calendar, endDay: Calendar): Long {
        val startUtc = Calendar.getInstance().apply {
            clear()
            set(startDay.get(Calendar.YEAR), startDay.get(Calendar.MONTH), startDay.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        val endUtc = Calendar.getInstance().apply {
            clear()
            set(endDay.get(Calendar.YEAR), endDay.get(Calendar.MONTH), endDay.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
        val diff = endUtc - startUtc
        return Math.round(diff.toDouble() / TimeUnit.DAYS.toMillis(1).toDouble())
    }
}
