package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val title: String,
    val description: String = "",
    val notes: String = "",
    val dueDate: Long, // timestamp (start of day or specific time)
    val hasTime: Boolean = false,
    val startTime: Long = 0L, // timestamp (including time)
    val endTime: Long = 0L,   // timestamp (including time)
    val priority: String = "MEDIUM", // LOW, MEDIUM, HIGH, CRITICAL
    val categoryName: String = "Personal",
    val isCompleted: Boolean = false,
    val isArchived: Boolean = false,
    val isStatic: Boolean = false,
    val colorHex: String = "#4CAF50",
    val repeatRule: String = "NONE", // NONE, DAILY, WEEKDAYS, WEEKENDS, WEEKLY, MONTHLY, YEARLY, CUSTOM_X_DAYS
    val repeatInterval: Int = 1,
    val reminderOffsetMinutes: Int = 0, // 0 = at event time, -1 = no reminder, otherwise offset minutes
    val lastReminderTime: Long = 0L,
    val vibrationEnabled: Boolean = true,
    val customSound: String? = null,
    val checklistJson: String = "[]", // serialized ChecklistItem list
    val createdDate: Long = System.currentTimeMillis(),
    val updatedDate: Long = System.currentTimeMillis()
)

data class ChecklistItem(
    val id: String,
    val text: String,
    val isChecked: Boolean = false
)

enum class TaskPriority(val title: String, val colorHex: String) {
    LOW("Low", "#2196F3"),
    MEDIUM("Medium", "#4CAF50"),
    HIGH("High", "#FF9800"),
    CRITICAL("Critical", "#F44336")
}

enum class RepeatRule(val label: String) {
    NONE("No Repeat"),
    DAILY("Daily"),
    WEEKDAYS("Weekdays (Mon-Fri)"),
    WEEKENDS("Weekends (Sat-Sun)"),
    WEEKLY("Weekly"),
    MONTHLY("Monthly"),
    YEARLY("Yearly"),
    CUSTOM_X_DAYS("Every X Days")
}
