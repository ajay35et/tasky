package com.example.data.repository

import com.example.data.local.CategoryDao
import com.example.data.local.ReminderHistoryDao
import com.example.data.local.TaskDao
import com.example.data.model.Category
import com.example.data.model.ReminderHistory
import com.example.data.model.Task
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class TaskRepository(
    private val taskDao: TaskDao,
    private val categoryDao: CategoryDao,
    private val reminderHistoryDao: ReminderHistoryDao
) {
    val allTasks: Flow<List<Task>> = taskDao.getAllTasks()
    val activeReminderTasks: Flow<List<Task>> = taskDao.getActiveReminderTasksFlow()
    val allCategories: Flow<List<Category>> = categoryDao.getAllCategories()
        .map { list -> com.example.data.model.DefaultCategories.sortCategories(list) }
    val allHistory: Flow<List<ReminderHistory>> = reminderHistoryDao.getAllHistory()

    suspend fun getTaskById(id: Int): Task? {
        return taskDao.getTaskById(id)
    }

    fun getTaskByIdFlow(id: Int): Flow<Task?> {
        return taskDao.getTaskByIdFlow(id)
    }

    suspend fun insertTask(task: Task): Long {
        return taskDao.insertTask(task)
    }

    suspend fun updateTask(task: Task) {
        taskDao.updateTask(task)
    }

    suspend fun deleteTask(task: Task) {
        taskDao.deleteTask(task)
    }

    fun searchTasks(query: String): Flow<List<Task>> {
        return taskDao.searchTasks(query)
    }

    suspend fun insertCategory(category: Category) {
        categoryDao.insertCategory(category)
    }

    suspend fun deleteCategory(category: Category) {
        if (com.example.data.model.DefaultCategories.isReservedCategory(category.name)) return
        categoryDao.deleteCategory(category)
    }

    suspend fun getPendingAlarms(): List<Task> {
        return taskDao.getPendingAlarms()
    }

    suspend fun getAllActiveNonStaticTasks(): List<Task> {
        return taskDao.getAllActiveNonStaticTasks()
    }

    suspend fun getAllTasksForBackup(): List<Task> {
        return taskDao.getAllTasksForBackup()
    }

    suspend fun ensureStaticCategory() {
        val existing = categoryDao.getAllCategoryNames().map { it.trim().lowercase() }.toSet()
        if (com.example.data.model.DefaultCategories.STATIC_CATEGORY_NAME.lowercase() !in existing) {
            categoryDao.insertCategory(com.example.data.model.DefaultCategories.staticCategory)
        }
    }

    suspend fun getCategoryCount(): Int {
        return categoryDao.getCategoryCount()
    }

    suspend fun insertHistory(history: ReminderHistory) {
        reminderHistoryDao.insertHistory(history)
    }

    suspend fun clearHistory() {
        reminderHistoryDao.clearHistory()
    }

    suspend fun syncCategoriesV2() {
        taskDao.reassignTasksCategory(
            sourceCategories = listOf("Gaming", "Medicine", "gaming", "medicine"),
            targetCategory = "Personal",
            targetColorHex = "#4CAF50"
        )
        taskDao.reassignTasksCategory(
            sourceCategories = listOf("Drink", "drink"),
            targetCategory = "Drink Water",
            targetColorHex = "#29B6F6"
        )
        categoryDao.deleteCategoriesByNames(com.example.data.model.DefaultCategories.removedNames)
        categoryDao.deduplicateCategories()
        val existingNames = categoryDao.getAllCategoryNames().map { it.trim().lowercase() }.toSet()
        val missingDefaults = com.example.data.model.DefaultCategories.list
            .filter { it.name.trim().lowercase() !in existingNames }
        if (missingDefaults.isNotEmpty()) {
            categoryDao.insertCategories(missingDefaults)
        }
    }
}
