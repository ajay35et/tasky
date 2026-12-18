package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "reminder_history")
data class ReminderHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val taskId: Int,
    val taskTitle: String,
    val triggeredTime: Long = System.currentTimeMillis(),
    val actionTaken: String // FIRED, DISMISSED, COMPLETED, SNOOZED_5, SNOOZED_10, SNOOZED_30
)
