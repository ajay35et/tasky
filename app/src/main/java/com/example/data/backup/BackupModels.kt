package com.example.data.backup

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class TaskyBackupPayload(
    val schemaVersion: Int = 1,
    val appId: String = "tasky",
    val exportedAt: Long = 0L,
    val tasks: List<BackupTask> = emptyList(),
    val categories: List<BackupCategory> = emptyList(),
    val reminderHistory: List<BackupHistory> = emptyList(),
    val snoozes: List<BackupSnoozeEntry> = emptyList(),
    val preferences: BackupPreferences = BackupPreferences()
)

@JsonClass(generateAdapter = true)
data class BackupTask(
    val id: Int = 0,
    val title: String = "",
    val description: String = "",
    val notes: String = "",
    val dueDate: Long = 0L,
    val hasTime: Boolean = false,
    val startTime: Long = 0L,
    val endTime: Long = 0L,
    val priority: String = "MEDIUM",
    val categoryName: String = "Personal",
    val isCompleted: Boolean = false,
    val isArchived: Boolean = false,
    val isStatic: Boolean = false,
    val colorHex: String = "#4CAF50",
    val repeatRule: String = "NONE",
    val repeatInterval: Int = 1,
    val reminderOffsetMinutes: Int = 0,
    val lastReminderTime: Long = 0L,
    val vibrationEnabled: Boolean = true,
    val customSound: String? = null,
    val checklistJson: String = "[]",
    val createdDate: Long = 0L,
    val updatedDate: Long = 0L
)

@JsonClass(generateAdapter = true)
data class BackupCategory(
    val id: Int = 0,
    val name: String = "",
    val colorHex: String = "#4CAF50",
    val iconName: String = "person"
)

@JsonClass(generateAdapter = true)
data class BackupHistory(
    val id: Int = 0,
    val taskId: Int = 0,
    val taskTitle: String = "",
    val triggeredTime: Long = 0L,
    val actionTaken: String = "FIRED"
)

@JsonClass(generateAdapter = true)
data class BackupSnoozeEntry(
    val taskId: Int = 0,
    val snoozeTimeMillis: Long = 0L,
    val attemptCount: Int = 1
)

@JsonClass(generateAdapter = true)
data class BackupPreferences(
    val theme: String = "DARK",
    val accentColor: String = "#FFD700",
    val vibrationEnabled: Boolean = true,
    val sound: String = "default",
    val defaultReminderOffset: Int = 0,
    val biometricLock: Boolean = false,
    val firstDayOfWeek: Int = 2,
    val timeFormat24h: Boolean = false,
    val username: String = "Ajay",
    val betaTesterEnabled: Boolean = false,
    val autoUpdateNotificationsEnabled: Boolean = true
)

sealed class ExportBackupResult {
    data class Success(
        val exportedTaskCount: Int,
        val exportedCategoryCount: Int,
        val exportedHistoryCount: Int
    ) : ExportBackupResult()

    data class Error(val message: String) : ExportBackupResult()
}

sealed class ImportBackupResult {
    data class Success(
        val importedTaskCount: Int,
        val skippedDuplicateTaskCount: Int,
        val importedCategoryCount: Int,
        val importedHistoryCount: Int,
        val scheduledAlarmCount: Int
    ) : ImportBackupResult()

    data class Error(val message: String) : ImportBackupResult()
}
