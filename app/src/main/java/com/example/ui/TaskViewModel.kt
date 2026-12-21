package com.example.ui

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.backup.BackupManager
import com.example.data.backup.ExportBackupResult
import com.example.data.backup.ImportBackupResult
import com.example.data.local.AppDatabase
import com.example.data.model.Category
import com.example.data.model.DefaultCategories
import com.example.data.model.ReminderHistory
import com.example.data.model.Task
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.MuteStorage
import com.example.data.preference.SettingsDataStore
import com.example.data.preference.SnoozeStorage
import com.example.data.recurrence.RecurrenceHelper
import com.example.data.repository.TaskRepository
import com.example.data.update.AppUpdateChecker
import com.example.data.update.AppUpdateNotificationHelper
import com.example.data.update.AppUpdateScheduler
import com.example.data.update.GitHubReleaseVersion
import com.example.data.update.UpdateCheckResult
import com.example.receiver.TaskAlarmScheduler
import com.example.util.AppLifecycleController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.Calendar

sealed class UpdateUiState {
    data object Idle : UpdateUiState()
    data class Checking(val manual: Boolean) : UpdateUiState()
    data class Available(
        val release: GitHubReleaseVersion,
        val isBetaChannel: Boolean,
        val manual: Boolean
    ) : UpdateUiState()
    data class UpToDate(
        val currentVersionName: String,
        val checkedBeta: Boolean,
        val manual: Boolean
    ) : UpdateUiState()
    data class NotConfigured(val manual: Boolean) : UpdateUiState()
    data class Error(val message: String, val manual: Boolean) : UpdateUiState()
}

data class NextReminderInfo(
    val task: Task,
    val triggerTimeMillis: Long,
    val isSnoozed: Boolean
)

fun computeTaskTriggerTimeMillis(task: Task): Long {
    val base = if (task.hasTime) task.startTime else task.dueDate
    return base - (task.reminderOffsetMinutes * 60_000L)
}

fun priorityRank(priority: String): Int = when (priority.uppercase()) {
    "CRITICAL" -> 4
    "HIGH" -> 3
    "MEDIUM" -> 2
    else -> 1
}

fun findNextReminder(
    tasks: List<Task>,
    snoozes: Map<Int, Long>,
    now: Long = System.currentTimeMillis()
): NextReminderInfo? {
    return tasks
        .asSequence()
        .filter { !it.isStatic && !it.isCompleted && !it.isArchived && it.reminderOffsetMinutes >= 0 }
        .mapNotNull { task ->
            val isRepeating = RecurrenceHelper.isRepeating(task)
            val snoozeTime = snoozes[task.id] ?: 0L
            val useSnooze = snoozeTime > now && (isRepeating || task.endTime <= 0L || snoozeTime <= task.endTime)
            if (useSnooze) {
                return@mapNotNull NextReminderInfo(
                    task = task,
                    triggerTimeMillis = snoozeTime,
                    isSnoozed = true
                )
            }

            val effectiveTrigger = if (isRepeating) {
                val storedTrigger = computeTaskTriggerTimeMillis(task)
                if (storedTrigger > now) {
                    storedTrigger
                } else {
                    val nextOcc = RecurrenceHelper.nextOccurrence(task, now)
                    val nextTrigger = computeTaskTriggerTimeMillis(nextOcc)
                    if (nextTrigger > now) nextTrigger else return@mapNotNull null
                }
            } else {
                if (task.endTime > 0L && now >= task.endTime) return@mapNotNull null
                val t = computeTaskTriggerTimeMillis(task)
                if (t > now && (task.endTime <= 0L || t <= task.endTime)) t else return@mapNotNull null
            }

            NextReminderInfo(
                task = task,
                triggerTimeMillis = effectiveTrigger,
                isSnoozed = false
            )
        }
        .minWithOrNull(
            compareBy<NextReminderInfo>(
                { it.triggerTimeMillis },
                { -priorityRank(it.task.priority) },
                { it.task.id }
            )
        )
}

@OptIn(ExperimentalCoroutinesApi::class)
class TaskViewModel(
    private val repository: TaskRepository,
    private val settingsDataStore: SettingsDataStore,
    private val context: Context
) : ViewModel() {

    companion object {
        private const val TAG = "TaskViewModel"
    }

    private val alarmScheduler = TaskAlarmScheduler(context)

    private val _hasLoadedInitialData = MutableStateFlow(false)
    val hasLoadedInitialData: StateFlow<Boolean> = _hasLoadedInitialData.asStateFlow()

    private val _notificationsMuted = MutableStateFlow(MuteStorage.isMuted(context))
    val notificationsMuted: StateFlow<Boolean> = _notificationsMuted.asStateFlow()

    private val _appActive = MutableStateFlow(AppActiveStorage.isActive(context))
    val appActive: StateFlow<Boolean> = _appActive.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                if (!settingsDataStore.categoriesV2DoneFlow.first()) {
                    repository.syncCategoriesV2()
                    settingsDataStore.setCategoriesV2Done(true)
                    Log.d(TAG, "One-time category v2 sync completed")
                }
                repository.ensureStaticCategory()
            } catch (e: Exception) {
                Log.e(TAG, "Category v2 / static sync failed", e)
            }
            try {
                if (!settingsDataStore.repeatDedupDoneFlow.first()) {
                    RecurrenceHelper.deduplicateRepeatingTasks(context, repository, alarmScheduler)
                    settingsDataStore.setRepeatDedupDone(true)
                    updateWidget()
                }
            } catch (e: Exception) {
                Log.e(TAG, "Repeating task dedup failed", e)
            }
        }
        viewModelScope.launch {
            try {
                if (MuteStorage.hasKey(context)) {
                    val prefMuted = MuteStorage.isMuted(context)
                    _notificationsMuted.value = prefMuted
                    settingsDataStore.setNotificationsMuted(prefMuted)
                } else {
                    val dsMuted = settingsDataStore.notificationsMutedFlow.first()
                    MuteStorage.setMuted(context, dsMuted)
                    _notificationsMuted.value = dsMuted
                }
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync notificationsMuted", e)
            }
        }
        viewModelScope.launch {
            try {
                val resolvedActive = if (AppActiveStorage.hasKey(context)) {
                    val prefActive = AppActiveStorage.isActive(context)
                    settingsDataStore.setAppActive(prefActive)
                    prefActive
                } else {
                    val dsActive = settingsDataStore.appActiveFlow.first()
                    AppActiveStorage.setActive(context, dsActive)
                    dsActive
                }
                _appActive.value = resolvedActive
                AppLifecycleController.publishDynamicShortcut(context, resolvedActive)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to sync appActive", e)
            }
        }
    }

    fun refreshAppActiveFromStorage(): Boolean {
        val active = AppActiveStorage.isActive(context)
        _appActive.value = active
        AppLifecycleController.publishDynamicShortcut(context, active)
        return active
    }

    fun shutDownApp() {
        _appActive.value = false
        AppActiveStorage.setActive(context, false)
        viewModelScope.launch {
            val db = AppDatabase.getDatabase(context, viewModelScope)
            AppLifecycleController.shutDownApp(context, db, settingsDataStore)
        }
    }

    fun activateApp(onSynced: () -> Unit = {}) {
        _appActive.value = true
        AppActiveStorage.setActive(context, true)
        viewModelScope.launch {
            val db = AppDatabase.getDatabase(context, viewModelScope)
            AppLifecycleController.activateApp(context, db, settingsDataStore)
            onSynced()
        }
    }

    // Data Flows
    val tasks: StateFlow<List<Task>> = repository.allTasks
        .onEach { _hasLoadedInitialData.value = true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val nextReminderInfo: StateFlow<NextReminderInfo?> = combine(
        repository.activeReminderTasks,
        SnoozeStorage.observeSnoozes(context)
    ) { activeTasks, snoozes ->
        activeTasks to snoozes
    }.flatMapLatest { (activeTasks, snoozes) ->
        flow {
            while (true) {
                val now = System.currentTimeMillis()
                val next = findNextReminder(activeTasks, snoozes, now)
                emit(next)
                val waitMillis = if (next != null) {
                    (next.triggerTimeMillis - now + 150L).coerceIn(500L, 30_000L)
                } else {
                    30_000L
                }
                delay(waitMillis)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val categories: StateFlow<List<Category>> = repository.allCategories
        .map { DefaultCategories.sortCategories(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val history: StateFlow<List<ReminderHistory>> = repository.allHistory
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    suspend fun getTaskById(id: Int): Task? {
        return repository.getTaskById(id)
    }

    fun getTaskByIdFlow(id: Int): Flow<Task?> {
        return repository.getTaskByIdFlow(id)
    }

    // UI state filters
    val searchQuery = MutableStateFlow("")
    val selectedFilter = MutableStateFlow("ALL") // ALL, TODAY, WEEK, MONTH, OVERDUE, COMPLETED
    val selectedCategory = MutableStateFlow<String?>(null)
    val selectedCalendarDate = MutableStateFlow(System.currentTimeMillis())

    // Settings flows
    val theme = settingsDataStore.themeFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "LIGHT")
    val accentColor = settingsDataStore.accentColorFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "#7462DB")
    val vibrationEnabled = settingsDataStore.vibrationFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val defaultReminderOffset = settingsDataStore.defaultReminderOffsetFlow.stateIn(viewModelScope, SharingStarted.Eagerly, 0)
    val biometricLock = settingsDataStore.biometricLockFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val firstDayOfWeek = settingsDataStore.firstDayOfWeekFlow.stateIn(viewModelScope, SharingStarted.Eagerly, 2)
    val timeFormat24h = settingsDataStore.timeFormat24hFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val username = settingsDataStore.usernameFlow.stateIn(viewModelScope, SharingStarted.Eagerly, "Ajay")
    val overlayPromptShown = settingsDataStore.overlayPromptShownFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val reminderSetupPromptShown = settingsDataStore.reminderSetupPromptShownFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val betaTesterEnabled = settingsDataStore.betaTesterFlow.stateIn(viewModelScope, SharingStarted.Eagerly, false)
    val autoUpdateNotificationsEnabled = settingsDataStore.autoUpdateNotificationsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, true)
    val lastUpdateCheckTime = settingsDataStore.lastUpdateCheckTimeFlow.stateIn(viewModelScope, SharingStarted.Eagerly, 0L)

    private val _updateUiState = MutableStateFlow<UpdateUiState>(UpdateUiState.Idle)
    val updateUiState: StateFlow<UpdateUiState> = _updateUiState.asStateFlow()

    private val _availableUpdate = MutableStateFlow<GitHubReleaseVersion?>(null)
    val availableUpdate: StateFlow<GitHubReleaseVersion?> = _availableUpdate.asStateFlow()

    private val _availableUpdateIsBeta = MutableStateFlow(false)
    val availableUpdateIsBeta: StateFlow<Boolean> = _availableUpdateIsBeta.asStateFlow()

    private var dismissedVersionCodeInSession: Int? = null

    private val _backupInProgress = MutableStateFlow(false)
    val backupInProgress: StateFlow<Boolean> = _backupInProgress.asStateFlow()

    // Filtered Tasks
    val filteredTasks: StateFlow<List<Task>> = combine(
        tasks,
        searchQuery,
        selectedFilter,
        selectedCategory
    ) { taskList, query, filter, cat ->
        var list = taskList

        if (query.isNotEmpty()) {
            list = list.filter {
                it.title.contains(query, ignoreCase = true) ||
                    it.description.contains(query, ignoreCase = true) ||
                    it.notes.contains(query, ignoreCase = true)
            }
        }

        if (cat != null) {
            list = list.filter { it.categoryName.equals(cat, ignoreCase = true) }
        }

        val calendar = Calendar.getInstance()

        val startOfToday = calendar.apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val endOfToday = calendar.apply {
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        list = when (filter) {
            "STATIC" -> list.filter { it.isStatic }.sortedByDescending { it.createdDate }
            "TODAY" -> list.filter {
                !it.isStatic && RecurrenceHelper.isStoredOnDay(it, Calendar.getInstance())
            }
            "WEEK" -> {
                calendar.timeInMillis = startOfToday
                calendar.set(Calendar.DAY_OF_WEEK, calendar.firstDayOfWeek)
                val startOfWeek = calendar.timeInMillis
                calendar.add(Calendar.DAY_OF_YEAR, 7)
                val endOfWeek = calendar.timeInMillis
                list.filter {
                    if (it.isStatic) return@filter false
                    val t = if (it.hasTime) it.startTime else it.dueDate
                    t in startOfWeek until endOfWeek
                }
            }
            "MONTH" -> {
                calendar.timeInMillis = startOfToday
                calendar.set(Calendar.DAY_OF_MONTH, 1)
                val startOfMonth = calendar.timeInMillis
                calendar.add(Calendar.MONTH, 1)
                val endOfMonth = calendar.timeInMillis
                list.filter {
                    if (it.isStatic) return@filter false
                    val t = if (it.hasTime) it.startTime else it.dueDate
                    t in startOfMonth until endOfMonth
                }
            }
            "OVERDUE" -> list.filter {
                if (it.isStatic) return@filter false
                val t = if (it.hasTime) it.startTime else it.dueDate
                !it.isCompleted && t < startOfToday
            }
            "COMPLETED" -> list.filter { !it.isStatic && it.isCompleted }
            else -> list.filter { !it.isStatic }
        }

        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Database Actions
    fun insertTask(task: Task) {
        viewModelScope.launch {
            val normalizedTask = if (task.isStatic || DefaultCategories.isReservedCategory(task.categoryName)) {
                val now = System.currentTimeMillis()
                task.copy(
                    isStatic = true,
                    categoryName = DefaultCategories.STATIC_CATEGORY_NAME,
                    colorHex = DefaultCategories.STATIC_COLOR_HEX,
                    hasTime = false,
                    repeatRule = "NONE",
                    repeatInterval = 1,
                    reminderOffsetMinutes = -1,
                    startTime = 0L,
                    endTime = 0L,
                    dueDate = if (task.createdDate > 0L) task.createdDate else now
                )
            } else {
                task
            }
            val id = repository.insertTask(normalizedTask)
            val insertedTask = normalizedTask.copy(id = id.toInt())
            if (!insertedTask.isStatic) {
                val res = alarmScheduler.scheduleAlarm(insertedTask)
                Log.d(TAG, "insertTask id=${insertedTask.id} scheduleResult=$res")
            }
            updateWidget()
        }
    }

    fun updateTask(task: Task) {
        viewModelScope.launch {
            val oldTask = repository.getTaskById(task.id)
            alarmScheduler.cancelAlarm(task)

            val isStatic = task.isStatic || DefaultCategories.isReservedCategory(task.categoryName)
            val normalizedTask = if (isStatic) {
                task.copy(
                    isStatic = true,
                    categoryName = DefaultCategories.STATIC_CATEGORY_NAME,
                    colorHex = DefaultCategories.STATIC_COLOR_HEX,
                    hasTime = false,
                    repeatRule = "NONE",
                    repeatInterval = 1,
                    reminderOffsetMinutes = -1,
                    startTime = 0L,
                    endTime = 0L,
                    dueDate = oldTask?.createdDate ?: task.createdDate,
                    lastReminderTime = 0L,
                    updatedDate = System.currentTimeMillis()
                )
            } else {
                val scheduleChanged = oldTask == null ||
                    oldTask.isStatic != task.isStatic ||
                    oldTask.dueDate != task.dueDate ||
                    oldTask.hasTime != task.hasTime ||
                    oldTask.startTime != task.startTime ||
                    oldTask.endTime != task.endTime ||
                    oldTask.reminderOffsetMinutes != task.reminderOffsetMinutes
                task.copy(
                    lastReminderTime = if (scheduleChanged) 0L else task.lastReminderTime,
                    updatedDate = System.currentTimeMillis()
                )
            }
            repository.updateTask(normalizedTask)

            if (!normalizedTask.isStatic && !normalizedTask.isCompleted && !normalizedTask.isArchived) {
                val res = alarmScheduler.scheduleAlarm(normalizedTask)
                Log.d(
                    TAG,
                    "updateTask id=${normalizedTask.id} newTrigger=${computeTaskTriggerTimeMillis(normalizedTask)} result=$res"
                )
            } else {
                Log.d(TAG, "updateTask id=${normalizedTask.id} static/completed/archived -> alarm kept cancelled")
            }
            updateWidget()
        }
    }

    fun postponeTask(task: Task) {
        if (task.isStatic) return
        viewModelScope.launch {
            TaskAlarmScheduler.markTaskAnswered(context, task.id)
            alarmScheduler.cancelAlarm(task)

            val cal = Calendar.getInstance().apply { timeInMillis = task.dueDate }
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val newDueDate = cal.timeInMillis

            var newStartTime = task.startTime
            var newEndTime = task.endTime

            if (task.hasTime) {
                val startCal = Calendar.getInstance().apply { timeInMillis = task.startTime }
                startCal.add(Calendar.DAY_OF_YEAR, 1)
                newStartTime = startCal.timeInMillis

                if (task.endTime > 0L) {
                    val endCal = Calendar.getInstance().apply { timeInMillis = task.endTime }
                    endCal.add(Calendar.DAY_OF_YEAR, 1)
                    newEndTime = endCal.timeInMillis
                }
            }

            val updated = task.copy(
                dueDate = newDueDate,
                startTime = newStartTime,
                endTime = newEndTime,
                isCompleted = false,
                lastReminderTime = 0L,
                updatedDate = System.currentTimeMillis()
            )
            repository.updateTask(updated)
            alarmScheduler.scheduleAlarm(updated)
            updateWidget()
        }
    }

    fun ignoreTask(task: Task) {
        if (task.isStatic) return
        viewModelScope.launch {
            TaskAlarmScheduler.markTaskAnswered(context, task.id)
            alarmScheduler.cancelAlarm(task)
            repository.insertHistory(
                ReminderHistory(
                    taskId = task.id,
                    taskTitle = task.title,
                    actionTaken = "SKIPPED"
                )
            )
            if (RecurrenceHelper.isRepeating(task)) {
                val nextTask = RecurrenceHelper.nextOccurrence(task, System.currentTimeMillis())
                repository.updateTask(nextTask)
                alarmScheduler.scheduleAlarm(nextTask)
            } else {
                val updated = task.copy(
                    isArchived = true,
                    updatedDate = System.currentTimeMillis()
                )
                repository.updateTask(updated)
            }
            updateWidget()
        }
    }

    fun toggleTaskCompletion(task: Task) {
        if (task.isStatic) return
        viewModelScope.launch {

            if (!task.isCompleted) {
                TaskAlarmScheduler.markTaskAnswered(context, task.id)
                alarmScheduler.cancelAlarm(task)
                repository.insertHistory(
                    ReminderHistory(
                        taskId = task.id,
                        taskTitle = task.title,
                        actionTaken = "COMPLETED"
                    )
                )
                if (RecurrenceHelper.isRepeating(task)) {
                    val nextTask = RecurrenceHelper.nextOccurrence(task, System.currentTimeMillis())
                    repository.updateTask(nextTask)
                    alarmScheduler.scheduleAlarm(nextTask)
                } else {
                    val updated = task.copy(
                        isCompleted = true,
                        updatedDate = System.currentTimeMillis()
                    )
                    repository.updateTask(updated)
                }
            } else {
                val reopened = task.copy(
                    isCompleted = false,
                    updatedDate = System.currentTimeMillis()
                )
                repository.updateTask(reopened)
                alarmScheduler.scheduleAlarm(reopened)
            }
            updateWidget()
        }
    }

    fun deleteTask(task: Task) {
        viewModelScope.launch {
            TaskAlarmScheduler.markTaskAnswered(context, task.id)
            alarmScheduler.cancelAlarm(task)
            repository.deleteTask(task)
            updateWidget()
        }
    }

    fun duplicateTask(task: Task) {
        viewModelScope.launch {
            val dup = task.copy(
                id = 0,
                isCompleted = false,
                lastReminderTime = 0L,
                createdDate = System.currentTimeMillis(),
                updatedDate = System.currentTimeMillis()
            )
            val newId = repository.insertTask(dup)
            if (!dup.isStatic) {
                alarmScheduler.scheduleAlarm(dup.copy(id = newId.toInt()))
            }
            updateWidget()
        }
    }

    fun scheduleTestReminderIn10Seconds() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val fireTime = now + 10_000L
            val dayStartCal = Calendar.getInstance().apply {
                timeInMillis = fireTime
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val testTask = Task(
                title = "Test Reminder",
                description = "Verifying notifications, exact alarms, and pop-up overlay.",
                dueDate = dayStartCal.timeInMillis,
                hasTime = true,
                startTime = fireTime,
                endTime = 0L,
                priority = "HIGH",
                categoryName = "",
                colorHex = "#FFD642",
                repeatRule = "NONE",
                reminderOffsetMinutes = 0,
                vibrationEnabled = vibrationEnabled.value,
                customSound = null,
                createdDate = now,
                updatedDate = now
            )
            val id = repository.insertTask(testTask)
            val savedTask = testTask.copy(id = id.toInt())
            val res = alarmScheduler.scheduleAlarm(savedTask)
            Log.d(TAG, "Scheduled test reminder taskId=${savedTask.id} fireTime=$fireTime result=$res")
            updateWidget()
        }
    }

    fun insertCategory(category: Category) {
        viewModelScope.launch {
            repository.insertCategory(category)
        }
    }

    fun deleteCategory(category: Category) {
        if (DefaultCategories.isReservedCategory(category.name)) return
        viewModelScope.launch {
            repository.deleteCategory(category)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
        }
    }

    // Settings Updates
    fun updateTheme(themeStr: String) {
        viewModelScope.launch {
            settingsDataStore.setTheme(themeStr)
        }
    }

    fun updateAccentColor(colorHex: String) {
        viewModelScope.launch {
            settingsDataStore.setAccentColor(colorHex)
        }
    }

    fun updateVibration(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setVibration(enabled)
        }
    }

    fun updateSound(sound: String) {
        viewModelScope.launch {
            settingsDataStore.setSound(sound)
        }
    }

    fun updateDefaultReminderOffset(offset: Int) {
        viewModelScope.launch {
            settingsDataStore.setDefaultReminderOffset(offset)
        }
    }

    fun updateBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setBiometricLock(enabled)
        }
    }

    fun updateFirstDayOfWeek(day: Int) {
        viewModelScope.launch {
            settingsDataStore.setFirstDayOfWeek(day)
        }
    }

    fun updateTimeFormat24h(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setTimeFormat24h(enabled)
        }
    }

    fun updateUsername(name: String) {
        viewModelScope.launch {
            settingsDataStore.setUsername(name)
        }
    }

    fun markOverlayPromptShown() {
        viewModelScope.launch {
            settingsDataStore.setOverlayPromptShown(true)
        }
    }

    fun markReminderSetupPromptShown() {
        viewModelScope.launch {
            settingsDataStore.setReminderSetupPromptShown(true)
            settingsDataStore.setOverlayPromptShown(true)
        }
    }

    fun toggleMute(): Boolean {
        val nextMuted = !_notificationsMuted.value
        _notificationsMuted.value = nextMuted
        MuteStorage.setMuted(context, nextMuted)
        viewModelScope.launch {
            try {
                settingsDataStore.setNotificationsMuted(nextMuted)
            } catch (e: Exception) {
                Log.e(TAG, "Failed to save notificationsMuted to DataStore", e)
            }
        }
        if (nextMuted) {
            dismissActiveReminderAlerts()
        }
        updateWidget()
        return nextMuted
    }

    private fun dismissActiveReminderAlerts() {
        try {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val active = nm.activeNotifications
            for (sbn in active) {
                val channelId = sbn.notification?.channelId.orEmpty()
                val isUpdateNotification =
                    channelId == AppUpdateNotificationHelper.CHANNEL_ID ||
                        sbn.id == AppUpdateNotificationHelper.NOTIFICATION_ID
                if (!isUpdateNotification) {
                    nm.cancel(sbn.tag, sbn.id)
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to dismiss active reminder notifications on mute", e)
        }

        try {
            val closeIntent = Intent(TaskAlarmScheduler.ACTION_CLOSE_OVERLAY).apply {
                setPackage(context.packageName)
                putExtra(TaskAlarmScheduler.EXTRA_CLOSE_ALL, true)
            }
            context.sendBroadcast(closeIntent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to broadcast close-all overlay on mute", e)
        }
    }

    fun updateBetaTester(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setBetaTester(enabled)
            settingsDataStore.setLastNotifiedVersionCode(0)
            checkForUpdates(isManual = false, force = true)
        }
    }

    fun updateAutoUpdateNotifications(enabled: Boolean) {
        viewModelScope.launch {
            settingsDataStore.setAutoUpdateNotifications(enabled)
            if (enabled) {
                AppUpdateScheduler.schedulePeriodicCheck(context)
            } else {
                AppUpdateScheduler.cancelPeriodicCheck(context)
            }
        }
    }

    fun syncUpdateSchedule() {
        viewModelScope.launch {
            val enabled = settingsDataStore.autoUpdateNotificationsFlow.first()
            if (enabled) {
                AppUpdateScheduler.schedulePeriodicCheck(context)
            } else {
                AppUpdateScheduler.cancelPeriodicCheck(context)
            }
        }
    }

    fun checkForUpdates(isManual: Boolean = true, force: Boolean = true) {
        viewModelScope.launch {
            val previousState = _updateUiState.value
            if (previousState is UpdateUiState.Checking) return@launch

            val now = System.currentTimeMillis()
            if (!isManual && !force) {
                val lastCheck = settingsDataStore.lastUpdateCheckTimeFlow.first()
                if (now - lastCheck < 10 * 60 * 1000L) {
                    return@launch
                }
            }

            if (isManual || previousState !is UpdateUiState.Available) {
                _updateUiState.value = UpdateUiState.Checking(manual = isManual)
            }
            val isBeta = settingsDataStore.betaTesterFlow.first()
            var result = AppUpdateChecker.checkForUpdate(isBetaTester = isBeta)

            if (!isManual && result is UpdateCheckResult.Error) {
                Log.w("TaskViewModel", "Auto update check failed (${result.message}); retrying once...")
                delay(1500L)
                result = AppUpdateChecker.checkForUpdate(isBetaTester = isBeta)
            }

            if (result is UpdateCheckResult.UpdateAvailable || result is UpdateCheckResult.UpToDate) {
                settingsDataStore.setLastUpdateCheckTime(System.currentTimeMillis())
            }

            _updateUiState.value = when (result) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _availableUpdate.value = result.release
                    _availableUpdateIsBeta.value = result.fromBetaChannel
                    settingsDataStore.setLastNotifiedVersionCode(result.release.latestVersionCode)
                    val suppressedForSession = !isManual &&
                        !result.release.forceUpdate &&
                        dismissedVersionCodeInSession == result.release.latestVersionCode
                    if (suppressedForSession) {
                        UpdateUiState.Idle
                    } else {
                        if (isManual) {
                            dismissedVersionCodeInSession = null
                        }
                        UpdateUiState.Available(
                            release = result.release,
                            isBetaChannel = result.fromBetaChannel,
                            manual = isManual
                        )
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _availableUpdate.value = null
                    _availableUpdateIsBeta.value = false
                    dismissedVersionCodeInSession = null
                    if (isManual) {
                        UpdateUiState.UpToDate(
                            currentVersionName = result.currentVersionName,
                            checkedBeta = result.checkedBetaChannel,
                            manual = true
                        )
                    } else {
                        UpdateUiState.Idle
                    }
                }
                UpdateCheckResult.NotConfigured -> {
                    if (isManual) {
                        UpdateUiState.NotConfigured(manual = true)
                    } else if (previousState is UpdateUiState.Available) {
                        previousState
                    } else {
                        UpdateUiState.Idle
                    }
                }
                is UpdateCheckResult.Error -> {
                    Log.w("TaskViewModel", "Update check error (manual=$isManual): ${result.message}")
                    if (isManual) {
                        UpdateUiState.Error(message = result.message, manual = true)
                    } else if (previousState is UpdateUiState.Available) {
                        previousState
                    } else {
                        UpdateUiState.Idle
                    }
                }
            }
        }
    }

    fun showUpdateFromNotification(release: GitHubReleaseVersion, isBetaChannel: Boolean) {
        _availableUpdate.value = release
        _availableUpdateIsBeta.value = isBetaChannel
        dismissedVersionCodeInSession = null
        _updateUiState.value = UpdateUiState.Available(
            release = release,
            isBetaChannel = isBetaChannel,
            manual = true
        )
    }

    fun reopenUpdateDialog() {
        val release = _availableUpdate.value ?: return
        dismissedVersionCodeInSession = null
        _updateUiState.value = UpdateUiState.Available(
            release = release,
            isBetaChannel = _availableUpdateIsBeta.value,
            manual = true
        )
    }

    fun dismissUpdateDialog() {
        val current = _updateUiState.value
        if (current is UpdateUiState.Available && current.release.forceUpdate) {
            return
        }
        if (current is UpdateUiState.Available) {
            dismissedVersionCodeInSession = current.release.latestVersionCode
        }
        _updateUiState.value = UpdateUiState.Idle
    }

    fun exportEncryptedBackup(
        uri: Uri,
        onResult: (ExportBackupResult) -> Unit
    ) {
        if (_backupInProgress.value) return
        viewModelScope.launch {
            _backupInProgress.value = true
            try {
                val database = AppDatabase.getDatabase(context, viewModelScope)
                val result = BackupManager.exportToUri(
                    context = context,
                    uri = uri,
                    database = database,
                    settingsDataStore = settingsDataStore
                )
                onResult(result)
            } finally {
                _backupInProgress.value = false
            }
        }
    }

    fun importEncryptedBackup(
        uri: Uri,
        onResult: (ImportBackupResult) -> Unit
    ) {
        if (_backupInProgress.value) return
        viewModelScope.launch {
            _backupInProgress.value = true
            try {
                val database = AppDatabase.getDatabase(context, viewModelScope)
                val result = BackupManager.importFromUri(
                    context = context,
                    uri = uri,
                    database = database
                )
                if (result is ImportBackupResult.Success) {
                    updateWidget()
                }
                onResult(result)
            } finally {
                _backupInProgress.value = false
            }
        }
    }

    private fun updateWidget() {
        val widgetIntent = Intent(context, com.example.widget.TaskFlowWidgetProvider::class.java).apply {
            action = "com.example.action.UPDATE_WIDGET"
        }
        context.sendBroadcast(widgetIntent)
    }
}

class TaskViewModelFactory(
    private val repository: TaskRepository,
    private val settingsDataStore: SettingsDataStore,
    private val context: Context
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TaskViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TaskViewModel(repository, settingsDataStore, context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
