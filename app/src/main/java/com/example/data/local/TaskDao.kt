package com.example.data.local

import androidx.room.*
import com.example.data.model.Category
import com.example.data.model.ReminderHistory
import com.example.data.model.Task
import kotlinx.coroutines.flow.Flow

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE isArchived = 0 ORDER BY dueDate ASC, startTime ASC")
    fun getAllTasks(): Flow<List<Task>>

    @Query("SELECT * FROM tasks ORDER BY id ASC")
    suspend fun getAllTasksForBackup(): List<Task>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getTaskById(id: Int): Task?

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun getTaskByIdFlow(id: Int): Flow<Task?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: Task): Long

    @Update
    suspend fun updateTask(task: Task)

    @Delete
    suspend fun deleteTask(task: Task)

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND isArchived = 0 AND isStatic = 0 AND reminderOffsetMinutes >= 0")
    suspend fun getPendingAlarms(): List<Task>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND isArchived = 0 AND isStatic = 0 AND reminderOffsetMinutes >= 0 ORDER BY CASE WHEN hasTime = 1 THEN startTime ELSE dueDate END ASC")
    fun getActiveReminderTasksFlow(): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE isCompleted = 0 AND isArchived = 0 AND isStatic = 0")
    suspend fun getAllActiveNonStaticTasks(): List<Task>

    @Query("SELECT * FROM tasks WHERE title LIKE '%' || :searchQuery || '%' OR description LIKE '%' || :searchQuery || '%' OR notes LIKE '%' || :searchQuery || '%'")
    fun searchTasks(searchQuery: String): Flow<List<Task>>

    @Query("UPDATE tasks SET categoryName = :targetCategory, colorHex = :targetColorHex WHERE categoryName IN (:sourceCategories)")
    suspend fun reassignTasksCategory(
        sourceCategories: List<String>,
        targetCategory: String,
        targetColorHex: String
    )
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY id ASC")
    fun getAllCategories(): Flow<List<Category>>

    @Query("SELECT * FROM categories ORDER BY id ASC")
    suspend fun getAllCategoriesList(): List<Category>

    @Query("SELECT name FROM categories")
    suspend fun getAllCategoryNames(): List<String>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategory(category: Category)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategories(categories: List<Category>)

    @Delete
    suspend fun deleteCategory(category: Category)

    @Query("DELETE FROM categories WHERE name IN (:names)")
    suspend fun deleteCategoriesByNames(names: List<String>)

    @Query("DELETE FROM categories WHERE id NOT IN (SELECT MIN(id) FROM categories GROUP BY LOWER(TRIM(name)))")
    suspend fun deduplicateCategories()

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun getCategoryCount(): Int
}

@Dao
interface ReminderHistoryDao {
    @Query("SELECT * FROM reminder_history ORDER BY triggeredTime DESC")
    fun getAllHistory(): Flow<List<ReminderHistory>>

    @Query("SELECT * FROM reminder_history ORDER BY triggeredTime ASC")
    suspend fun getAllHistoryList(): List<ReminderHistory>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: ReminderHistory)

    @Query("DELETE FROM reminder_history")
    suspend fun clearHistory()
}
