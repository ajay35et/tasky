package com.example.data.backup

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.room.withTransaction
import com.example.data.local.AppDatabase
import com.example.data.model.Category
import com.example.data.model.ReminderHistory
import com.example.data.model.Task
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.SettingsDataStore
import com.example.data.preference.SnoozeStorage
import com.example.receiver.ScheduleResult
import com.example.receiver.TaskAlarmScheduler
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Offline encrypted backup & merge-import manager for Tasky (.tasky format).
 *
 * File binary layout:
 * [5 bytes: ASCII magic "TSKY1"] [12 bytes: random GCM IV] [N bytes: AES-256-GCM(GZIP(UTF-8 JSON)) + 16-byte tag]
 */
object BackupManager {

    private const val TAG = "BackupManager"
    const val APP_ID = "tasky"
    const val SCHEMA_VERSION = 1
    const val INVALID_BACKUP_MESSAGE = "Invalid or unsupported Tasky backup file"
    const val AUTO_BACKUP_DIR_NAME = "auto_backups"
    const val AUTO_BACKUP_FILE_NAME = "tasky_auto_backup.tasky"
    private const val AUTO_BACKUP_TEMP_FILE_NAME = "tasky_auto_backup.tmp"
    const val WEEKLY_AUTO_BACKUP_INTERVAL_MS = 7L * 24 * 60 * 60 * 1000L

    private data class EncryptedBackupSnapshot(
        val encryptedBytes: ByteArray,
        val taskCount: Int,
        val categoryCount: Int,
        val historyCount: Int
    )

    private val MAGIC_HEADER = "TSKY1".toByteArray(Charsets.US_ASCII)
    private const val IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"

    // Safety bounds against malformed or oversized imported files
    private const val MAX_ENCRYPTED_FILE_BYTES = 25 * 1024 * 1024 // 25 MB
    private const val MAX_DECOMPRESSED_BYTES = 50 * 1024 * 1024   // 50 MB

    // App-internal secret bytes used for cross-device .tasky compatibility via SHA-256 -> AES-256 key
    private val INTERNAL_SECRET_PARTS = listOf(
        "Tasky",
        "Offline",
        "Vault",
        "fvwqx",
        "TSKY1",
        "AES256GCM"
    )

    private val VALID_PRIORITIES = setOf("LOW", "MEDIUM", "HIGH", "CRITICAL")
    private val VALID_REPEAT_RULES = setOf(
        "NONE", "DAILY", "WEEKDAYS", "WEEKENDS", "WEEKLY", "MONTHLY", "YEARLY", "CUSTOM_X_DAYS"
    )

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
    }

    private val payloadAdapter by lazy {
        moshi.adapter(TaskyBackupPayload::class.java)
    }

    private fun deriveAesKey(): SecretKeySpec {
        val digest = MessageDigest.getInstance("SHA-256")
        val combined = INTERNAL_SECRET_PARTS.joinToString(separator = "::").toByteArray(Charsets.UTF_8)
        val keyBytes = digest.digest(combined)
        return SecretKeySpec(keyBytes, "AES")
    }

    fun generateBackupFileName(timestampMillis: Long = System.currentTimeMillis()): String {
        val formatter = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
        return "tasky_backup_${formatter.format(Date(timestampMillis))}.tasky"
    }

    fun getAutoBackupDir(context: Context): File =
        File(context.filesDir, AUTO_BACKUP_DIR_NAME)

    fun getAutoBackupFile(context: Context): File =
        File(getAutoBackupDir(context), AUTO_BACKUP_FILE_NAME)

    private suspend fun buildEncryptedBackupSnapshot(
        context: Context,
        database: AppDatabase,
        settingsDataStore: SettingsDataStore,
        exportedAtMillis: Long = System.currentTimeMillis()
    ): EncryptedBackupSnapshot {
        val allTasks = database.taskDao().getAllTasksForBackup()
        val allCategories = com.example.data.model.DefaultCategories.sortCategories(
            database.categoryDao().getAllCategoriesList()
        )
        val allHistory = database.reminderHistoryDao().getAllHistoryList()
        val snoozeMap = SnoozeStorage.getAllSnoozes(context)

        val snoozeEntries = snoozeMap.entries.map { (taskId, snoozeTime) ->
            BackupSnoozeEntry(
                taskId = taskId,
                snoozeTimeMillis = snoozeTime,
                attemptCount = SnoozeStorage.getAttemptCount(context, taskId).coerceAtLeast(1)
            )
        }

        val prefs = BackupPreferences(
            theme = settingsDataStore.themeFlow.first(),
            accentColor = settingsDataStore.accentColorFlow.first(),
            vibrationEnabled = settingsDataStore.vibrationFlow.first(),
            sound = settingsDataStore.soundFlow.first(),
            defaultReminderOffset = settingsDataStore.defaultReminderOffsetFlow.first(),
            biometricLock = settingsDataStore.biometricLockFlow.first(),
            firstDayOfWeek = settingsDataStore.firstDayOfWeekFlow.first(),
            timeFormat24h = settingsDataStore.timeFormat24hFlow.first(),
            username = settingsDataStore.usernameFlow.first(),
            betaTesterEnabled = settingsDataStore.betaTesterFlow.first(),
            autoUpdateNotificationsEnabled = settingsDataStore.autoUpdateNotificationsFlow.first()
        )

        val payload = TaskyBackupPayload(
            schemaVersion = SCHEMA_VERSION,
            appId = APP_ID,
            exportedAt = exportedAtMillis,
            tasks = allTasks.map { task ->
                BackupTask(
                    id = task.id,
                    title = task.title,
                    description = task.description,
                    notes = task.notes,
                    dueDate = task.dueDate,
                    hasTime = task.hasTime,
                    startTime = task.startTime,
                    endTime = task.endTime,
                    priority = task.priority,
                    categoryName = task.categoryName,
                    isCompleted = task.isCompleted,
                    isArchived = task.isArchived,
                    isStatic = task.isStatic,
                    colorHex = task.colorHex,
                    repeatRule = task.repeatRule,
                    repeatInterval = task.repeatInterval,
                    reminderOffsetMinutes = task.reminderOffsetMinutes,
                    lastReminderTime = task.lastReminderTime,
                    vibrationEnabled = task.vibrationEnabled,
                    customSound = task.customSound,
                    checklistJson = task.checklistJson,
                    createdDate = task.createdDate,
                    updatedDate = task.updatedDate
                )
            },
            categories = allCategories.map { cat ->
                BackupCategory(
                    id = cat.id,
                    name = cat.name,
                    colorHex = cat.colorHex,
                    iconName = cat.iconName
                )
            },
            reminderHistory = allHistory.map { h ->
                BackupHistory(
                    id = h.id,
                    taskId = h.taskId,
                    taskTitle = h.taskTitle,
                    triggeredTime = h.triggeredTime,
                    actionTaken = h.actionTaken
                )
            },
            snoozes = snoozeEntries,
            preferences = prefs
        )

        val jsonBytes = payloadAdapter.toJson(payload).toByteArray(Charsets.UTF_8)
        val encryptedBytes = encodeAndEncrypt(jsonBytes)
        return EncryptedBackupSnapshot(
            encryptedBytes = encryptedBytes,
            taskCount = allTasks.size,
            categoryCount = allCategories.size,
            historyCount = allHistory.size
        )
    }

    suspend fun createRollingAutoBackupIfDue(
        context: Context,
        database: AppDatabase,
        settingsDataStore: SettingsDataStore
    ): ExportBackupResult? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val lastAutoBackup = settingsDataStore.lastAutoBackupTimeMillisFlow.first()
        val backupFile = getAutoBackupFile(context)

        if (now - lastAutoBackup < WEEKLY_AUTO_BACKUP_INTERVAL_MS && backupFile.exists()) {
            return@withContext null
        }

        val dir = getAutoBackupDir(context)
        val tempFile = File(dir, AUTO_BACKUP_TEMP_FILE_NAME)
        try {
            if (!dir.exists() && !dir.mkdirs()) {
                return@withContext ExportBackupResult.Error("Could not create auto-backup directory.")
            }

            val snapshot = buildEncryptedBackupSnapshot(
                context = context,
                database = database,
                settingsDataStore = settingsDataStore,
                exportedAtMillis = now
            )

            FileOutputStream(tempFile).use { fos ->
                fos.write(snapshot.encryptedBytes)
                fos.flush()
                try {
                    fos.fd.sync()
                } catch (_: Exception) {
                }
            }

            if (!tempFile.exists() || tempFile.length() <= 0L) {
                tempFile.delete()
                return@withContext ExportBackupResult.Error("Auto-backup temp file was empty.")
            }

            if (backupFile.exists()) {
                backupFile.delete()
            }

            val renamed = tempFile.renameTo(backupFile)
            if (!renamed) {
                tempFile.copyTo(backupFile, overwrite = true)
                tempFile.delete()
            }

            // Ensure only the single rolling tasky_auto_backup.tasky remains inside auto_backups/
            dir.listFiles()?.forEach { file ->
                if (file.isFile && file.name != AUTO_BACKUP_FILE_NAME) {
                    try {
                        file.delete()
                    } catch (_: Exception) {
                    }
                }
            }

            settingsDataStore.setLastAutoBackupTimeMillis(now)
            Log.d(
                TAG,
                "Weekly rolling auto-backup created: ${snapshot.taskCount} tasks, ${snapshot.categoryCount} categories, ${snapshot.historyCount} history records"
            )
            ExportBackupResult.Success(
                exportedTaskCount = snapshot.taskCount,
                exportedCategoryCount = snapshot.categoryCount,
                exportedHistoryCount = snapshot.historyCount
            )
        } catch (e: Exception) {
            try {
                if (tempFile.exists()) tempFile.delete()
            } catch (_: Exception) {
            }
            Log.e(TAG, "Weekly rolling auto-backup failed", e)
            ExportBackupResult.Error(e.localizedMessage ?: "Failed to create auto-backup.")
        }
    }

    suspend fun exportToUri(
        context: Context,
        uri: Uri,
        database: AppDatabase,
        settingsDataStore: SettingsDataStore
    ): ExportBackupResult = withContext(Dispatchers.IO) {
        try {
            val snapshot = buildEncryptedBackupSnapshot(
                context = context,
                database = database,
                settingsDataStore = settingsDataStore
            )

            val outputStream = context.contentResolver.openOutputStream(uri)
                ?: return@withContext ExportBackupResult.Error("Could not open destination file for writing.")

            outputStream.use { stream ->
                stream.write(snapshot.encryptedBytes)
                stream.flush()
            }

            Log.d(
                TAG,
                "Exported ${snapshot.taskCount} tasks, ${snapshot.categoryCount} categories, ${snapshot.historyCount} history records"
            )
            ExportBackupResult.Success(
                exportedTaskCount = snapshot.taskCount,
                exportedCategoryCount = snapshot.categoryCount,
                exportedHistoryCount = snapshot.historyCount
            )
        } catch (e: Exception) {
            Log.e(TAG, "Backup export failed", e)
            ExportBackupResult.Error(e.localizedMessage ?: "Failed to export backup file.")
        }
    }

    suspend fun importFromUri(
        context: Context,
        uri: Uri,
        database: AppDatabase
    ): ImportBackupResult = withContext(Dispatchers.IO) {
        try {
            val encryptedBytes = context.contentResolver.openInputStream(uri)?.use { input ->
                readBoundedBytes(input, MAX_ENCRYPTED_FILE_BYTES)
            } ?: return@withContext ImportBackupResult.Error(INVALID_BACKUP_MESSAGE)

            val jsonBytes = decryptAndDecode(encryptedBytes)
                ?: return@withContext ImportBackupResult.Error(INVALID_BACKUP_MESSAGE)

            val jsonString = String(jsonBytes, Charsets.UTF_8)
            val payload = try {
                payloadAdapter.fromJson(jsonString)
            } catch (_: Exception) {
                null
            }

            if (payload == null || payload.appId != APP_ID || payload.schemaVersion != SCHEMA_VERSION) {
                return@withContext ImportBackupResult.Error(INVALID_BACKUP_MESSAGE)
            }

            val categoryDao = database.categoryDao()
            val taskDao = database.taskDao()
            val historyDao = database.reminderHistoryDao()

            var importedCategories = 0
            var importedTasks = 0
            var skippedDuplicates = 0
            var importedHistory = 0
            val tasksToSchedule = mutableListOf<Pair<Task, BackupSnoozeEntry?>>()

            database.withTransaction {
                // 1. Merge Categories (never delete/overwrite existing categories)
                val existingCategoryKeys = categoryDao.getAllCategoriesList()
                    .map { normalizeKey(it.name) }
                    .toMutableSet()
                for (rawCat in payload.categories) {
                    val cleanName = rawCat.name.trim()
                    if (cleanName.isEmpty()) continue
                    val key = normalizeKey(cleanName)
                    if (existingCategoryKeys.add(key)) {
                        categoryDao.insertCategory(
                            Category(
                                id = 0, // Auto-generate new PK
                                name = cleanName,
                                colorHex = sanitizeColorHex(rawCat.colorHex, "#4CAF50"),
                                iconName = rawCat.iconName.trim().ifEmpty { "person" }
                            )
                        )
                        importedCategories++
                    }
                }

                // 2. Merge Tasks with deduplication (never delete/overwrite existing rows)
                val existingTasks = taskDao.getAllTasksForBackup()
                val existingDedupKeys = existingTasks
                    .map { taskDedupKey(it.title, it.hasTime, it.startTime, it.dueDate, it.categoryName, it.isStatic) }
                    .toMutableSet()
                val existingExactIds = existingTasks.associateBy {
                    taskExactIdentityKey(it.title, it.dueDate, it.startTime, it.createdDate, it.isStatic)
                }.mapValues { it.value.id }

                val snoozeByOldTaskId = payload.snoozes
                    .filter { it.taskId > 0 && it.snoozeTimeMillis > 0L }
                    .associateBy { it.taskId }

                val importedTaskIdMap = mutableMapOf<Int, Int>()

                for (rawTask in payload.tasks) {
                    val cleanTitle = rawTask.title.trim()
                    if (cleanTitle.isEmpty()) {
                        skippedDuplicates++
                        continue
                    }
                    val cleanCategory = rawTask.categoryName.trim()
                    val isStaticTask = rawTask.isStatic ||
                        com.example.data.model.DefaultCategories.isReservedCategory(cleanCategory)
                    val dedupKey = taskDedupKey(
                        title = cleanTitle,
                        hasTime = rawTask.hasTime,
                        startTime = rawTask.startTime,
                        dueDate = rawTask.dueDate,
                        categoryName = cleanCategory,
                        isStatic = isStaticTask
                    )
                    val exactKey = taskExactIdentityKey(
                        title = cleanTitle,
                        dueDate = rawTask.dueDate,
                        startTime = rawTask.startTime,
                        createdDate = rawTask.createdDate,
                        isStatic = isStaticTask
                    )

                    val existingIdForExact = if (rawTask.createdDate > 0L) existingExactIds[exactKey] else null
                    if (dedupKey in existingDedupKeys || existingIdForExact != null) {
                        skippedDuplicates++
                        if (existingIdForExact != null && rawTask.id > 0) {
                            importedTaskIdMap[rawTask.id] = existingIdForExact
                        }
                        continue
                    }

                    val now = System.currentTimeMillis()
                    val safePriority = rawTask.priority.trim().uppercase(Locale.US).let {
                        if (it in VALID_PRIORITIES) it else "MEDIUM"
                    }
                    val safeRepeatRule = rawTask.repeatRule.trim().uppercase(Locale.US).let {
                        if (it in VALID_REPEAT_RULES) it else "NONE"
                    }
                    val newTask = Task(
                        id = 0, // Always auto-generate PK so existing rows are never overwritten
                        title = cleanTitle,
                        description = rawTask.description,
                        notes = rawTask.notes,
                        dueDate = if (isStaticTask) (if (rawTask.createdDate > 0L) rawTask.createdDate else now) else rawTask.dueDate,
                        hasTime = if (isStaticTask) false else rawTask.hasTime,
                        startTime = if (isStaticTask) 0L else rawTask.startTime,
                        endTime = if (isStaticTask) 0L else rawTask.endTime,
                        priority = safePriority,
                        categoryName = if (isStaticTask) com.example.data.model.DefaultCategories.STATIC_CATEGORY_NAME else cleanCategory,
                        isCompleted = rawTask.isCompleted,
                        isArchived = rawTask.isArchived,
                        isStatic = isStaticTask,
                        colorHex = sanitizeColorHex(
                            if (isStaticTask) com.example.data.model.DefaultCategories.STATIC_COLOR_HEX else rawTask.colorHex,
                            if (isStaticTask) com.example.data.model.DefaultCategories.STATIC_COLOR_HEX else "#4CAF50"
                        ),
                        repeatRule = if (isStaticTask) "NONE" else safeRepeatRule,
                        repeatInterval = if (isStaticTask) 1 else rawTask.repeatInterval.coerceAtLeast(1),
                        reminderOffsetMinutes = if (isStaticTask) -1 else rawTask.reminderOffsetMinutes.coerceAtLeast(-1),
                        lastReminderTime = if (isStaticTask) 0L else rawTask.lastReminderTime,
                        vibrationEnabled = rawTask.vibrationEnabled,
                        customSound = rawTask.customSound,
                        checklistJson = rawTask.checklistJson.ifBlank { "[]" },
                        createdDate = if (rawTask.createdDate > 0L) rawTask.createdDate else now,
                        updatedDate = if (rawTask.updatedDate > 0L) rawTask.updatedDate else now
                    )

                    val insertedId = taskDao.insertTask(newTask).toInt()
                    val savedTask = newTask.copy(id = insertedId)
                    existingDedupKeys.add(dedupKey)
                    importedTasks++

                    if (rawTask.id > 0) {
                        importedTaskIdMap[rawTask.id] = insertedId
                    }

                    if (!savedTask.isCompleted && !savedTask.isArchived && !savedTask.isStatic) {
                        val snooze = if (rawTask.id > 0) snoozeByOldTaskId[rawTask.id] else null
                        tasksToSchedule.add(savedTask to snooze)
                    }
                }

                // 3. Merge Reminder History (never wipe existing history)
                val existingHistoryKeys = historyDao.getAllHistoryList()
                    .map { historyDedupKey(it.taskTitle, it.triggeredTime, it.actionTaken) }
                    .toMutableSet()
                for (rawHistory in payload.reminderHistory) {
                    val cleanTitle = rawHistory.taskTitle.trim()
                    val cleanAction = rawHistory.actionTaken.trim().uppercase(Locale.US)
                    if (cleanTitle.isEmpty() || cleanAction.isEmpty() || rawHistory.triggeredTime <= 0L) continue
                    val key = historyDedupKey(cleanTitle, rawHistory.triggeredTime, cleanAction)
                    if (existingHistoryKeys.add(key)) {
                        val mappedTaskId = importedTaskIdMap[rawHistory.taskId] ?: 0
                        historyDao.insertHistory(
                            ReminderHistory(
                                id = 0, // Auto-generate new PK
                                taskId = mappedTaskId,
                                taskTitle = cleanTitle,
                                triggeredTime = rawHistory.triggeredTime,
                                actionTaken = cleanAction
                            )
                        )
                        importedHistory++
                    }
                }
            }

            // 4. Re-schedule alarms and snoozes for newly imported ongoing/future tasks (only when active)
            val scheduler = TaskAlarmScheduler(context)
            val now = System.currentTimeMillis()
            var scheduledAlarms = 0
            if (AppActiveStorage.isActive(context)) {
                for ((task, snoozeEntry) in tasksToSchedule) {
                    if (task.isStatic) continue
                    if (snoozeEntry != null && snoozeEntry.snoozeTimeMillis > now) {
                        val snoozeValid = task.endTime <= 0L || snoozeEntry.snoozeTimeMillis <= task.endTime
                        if (snoozeValid) {
                            SnoozeStorage.setAttemptCount(
                                context,
                                task.id,
                                snoozeEntry.attemptCount.coerceAtLeast(1)
                            )
                            if (scheduler.scheduleSnoozeAlarm(task, snoozeEntry.snoozeTimeMillis)) {
                                scheduledAlarms++
                                continue
                            }
                        }
                    }

                    if (task.reminderOffsetMinutes >= 0) {
                        if (scheduler.scheduleAlarm(task) == ScheduleResult.SCHEDULED) {
                            scheduledAlarms++
                        }
                    }
                }
            }

            Log.d(
                TAG,
                "Merged backup: importedTasks=$importedTasks skipped=$skippedDuplicates categories=$importedCategories history=$importedHistory alarms=$scheduledAlarms"
            )
            ImportBackupResult.Success(
                importedTaskCount = importedTasks,
                skippedDuplicateTaskCount = skippedDuplicates,
                importedCategoryCount = importedCategories,
                importedHistoryCount = importedHistory,
                scheduledAlarmCount = scheduledAlarms
            )
        } catch (e: Exception) {
            Log.e(TAG, "Backup import failed", e)
            ImportBackupResult.Error(INVALID_BACKUP_MESSAGE)
        }
    }

    private fun encodeAndEncrypt(jsonBytes: ByteArray): ByteArray {
        val compressed = ByteArrayOutputStream().use { baos ->
            GZIPOutputStream(baos).use { gzip ->
                gzip.write(jsonBytes)
            }
            baos.toByteArray()
        }

        val iv = ByteArray(IV_LENGTH_BYTES)
        SecureRandom().nextBytes(iv)

        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, deriveAesKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
        val ciphertext = cipher.doFinal(compressed)

        return ByteArrayOutputStream(MAGIC_HEADER.size + iv.size + ciphertext.size).apply {
            write(MAGIC_HEADER)
            write(iv)
            write(ciphertext)
        }.toByteArray()
    }

    private fun decryptAndDecode(fileBytes: ByteArray): ByteArray? {
        val minLength = MAGIC_HEADER.size + IV_LENGTH_BYTES + (GCM_TAG_LENGTH_BITS / 8)
        if (fileBytes.size < minLength) return null

        // Strictly verify magic header "TSKY1"
        for (i in MAGIC_HEADER.indices) {
            if (fileBytes[i] != MAGIC_HEADER[i]) return null
        }

        val ivStart = MAGIC_HEADER.size
        val cipherStart = ivStart + IV_LENGTH_BYTES
        val iv = fileBytes.copyOfRange(ivStart, cipherStart)
        val ciphertext = fileBytes.copyOfRange(cipherStart, fileBytes.size)

        val compressed = try {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, deriveAesKey(), GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            return null
        }

        return try {
            GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
                readBoundedBytes(gzip, MAX_DECOMPRESSED_BYTES)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readBoundedBytes(input: InputStream, maxBytes: Int): ByteArray? {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            total += read
            if (total > maxBytes) {
                return null
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private fun normalizeKey(value: String): String = value.trim().lowercase(Locale.US)

    private fun taskDedupKey(
        title: String,
        hasTime: Boolean,
        startTime: Long,
        dueDate: Long,
        categoryName: String,
        isStatic: Boolean
    ): String {
        if (isStatic) {
            return "${normalizeKey(title)}|STATIC|${normalizeKey(categoryName)}"
        }
        val scheduledTime = if (hasTime) startTime else dueDate
        return "${normalizeKey(title)}|$scheduledTime|${normalizeKey(categoryName)}"
    }

    private fun taskExactIdentityKey(
        title: String,
        dueDate: Long,
        startTime: Long,
        createdDate: Long,
        isStatic: Boolean
    ): String {
        return if (isStatic) {
            "${normalizeKey(title)}|STATIC|$createdDate"
        } else {
            "${normalizeKey(title)}|$dueDate|$startTime|$createdDate"
        }
    }

    private fun historyDedupKey(
        taskTitle: String,
        triggeredTime: Long,
        actionTaken: String
    ): String {
        return "${normalizeKey(taskTitle)}|$triggeredTime|${actionTaken.trim().uppercase(Locale.US)}"
    }

    private fun sanitizeColorHex(raw: String, fallback: String): String {
        val trimmed = raw.trim()
        return if (trimmed.matches(Regex("^#[0-9A-Fa-f]{6}([0-9A-Fa-f]{2})?$"))) {
            trimmed
        } else {
            fallback
        }
    }
}
