package com.example.ui.legacy.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ChecklistItem
import com.example.data.model.Task
import com.example.ui.TaskViewModel
import com.example.ui.legacy.components.CategoryIcon
import com.example.ui.legacy.components.categoryColorFor
import com.example.ui.legacy.theme.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTaskScreen(
    viewModel: TaskViewModel,
    taskId: Int?,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val rawCategories by viewModel.categories.collectAsState()
    val categories = remember(rawCategories) {
        rawCategories.distinctBy { it.name.trim().lowercase() }
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val taskyColors = LocalTaskyColors.current
    val animationsEnabled = rememberAnimationsEnabled()

    var loadedTask by remember { mutableStateOf<Task?>(null) }
    LaunchedEffect(taskId) {
        if (taskId != null && taskId != -1) {
            val task = viewModel.getTaskById(taskId)
            if (task != null) {
                loadedTask = task
            }
        }
    }

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var selectedDate by remember { mutableStateOf(Calendar.getInstance()) }
    var hasTime by remember { mutableStateOf(false) }
    var selectedStartTime by remember { mutableStateOf(Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }) }
    var selectedEndTime by remember { mutableStateOf(Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 2) }) }
    var priority by remember { mutableStateOf("MEDIUM") }
    var categoryName by remember { mutableStateOf("") }
    var categoryColorHex by remember { mutableStateOf("#FFD642") }
    var repeatRule by remember { mutableStateOf("NONE") }
    var repeatInterval by remember { mutableStateOf(1) }
    var reminderOffsetMinutes by remember { mutableStateOf(0) }
    var vibrationEnabled by remember { mutableStateOf(true) }
    var customSound by remember { mutableStateOf<String?>("DEFAULT") }

    val ringtonePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            if (uri != null) {
                customSound = uri.toString()
                try {
                    val ringtone = RingtoneManager.getRingtone(context, uri)
                    ringtone?.play()
                    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                        try {
                            if (ringtone?.isPlaying == true) {
                                ringtone.stop()
                            }
                        } catch (_: Exception) {}
                    }, 1500)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    var checklistItems by remember { mutableStateOf(listOf<ChecklistItem>()) }
    var newChecklistItemText by remember { mutableStateOf("") }

    val moshi = remember { Moshi.Builder().add(KotlinJsonAdapterFactory()).build() }
    val checklistAdapter = remember {
        val type = Types.newParameterizedType(List::class.java, ChecklistItem::class.java)
        moshi.adapter<List<ChecklistItem>>(type)
    }

    LaunchedEffect(loadedTask) {
        loadedTask?.let { task ->
            title = task.title
            description = task.description
            notes = task.notes
            selectedDate = Calendar.getInstance().apply { timeInMillis = task.dueDate }
            hasTime = task.hasTime
            if (task.hasTime) {
                selectedStartTime = Calendar.getInstance().apply { timeInMillis = task.startTime }
                selectedEndTime = Calendar.getInstance().apply { timeInMillis = task.endTime }
            }
            priority = task.priority
            categoryName = task.categoryName
            categoryColorHex = task.colorHex
            repeatRule = task.repeatRule
            repeatInterval = task.repeatInterval
            reminderOffsetMinutes = task.reminderOffsetMinutes
            vibrationEnabled = task.vibrationEnabled
            customSound = task.customSound ?: "DEFAULT"

            checklistItems = try {
                checklistAdapter.fromJson(task.checklistJson) ?: emptyList()
            } catch (_: Exception) {
                emptyList()
            }
        }
    }

    val dateFormat = remember { SimpleDateFormat("EEE, d MMM yyyy", Locale.getDefault()) }
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val isEditing = taskId != null && taskId != -1

    fun saveTaskAndExit() {
        if (title.isBlank()) return
        val calendarDate = Calendar.getInstance().apply {
            timeInMillis = selectedDate.timeInMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        var startMillis = 0L
        var endMillis = 0L

        if (hasTime) {
            val startCombined = Calendar.getInstance().apply {
                set(Calendar.YEAR, selectedDate.get(Calendar.YEAR))
                set(Calendar.MONTH, selectedDate.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, selectedDate.get(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, selectedStartTime.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, selectedStartTime.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val endCombined = Calendar.getInstance().apply {
                set(Calendar.YEAR, selectedDate.get(Calendar.YEAR))
                set(Calendar.MONTH, selectedDate.get(Calendar.MONTH))
                set(Calendar.DAY_OF_MONTH, selectedDate.get(Calendar.DAY_OF_MONTH))
                set(Calendar.HOUR_OF_DAY, selectedEndTime.get(Calendar.HOUR_OF_DAY))
                set(Calendar.MINUTE, selectedEndTime.get(Calendar.MINUTE))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            startMillis = startCombined.timeInMillis
            endMillis = endCombined.timeInMillis
            if (endMillis < startMillis) {
                endMillis = startMillis + 3_600_000L
            }
        }

        val checklistJsonStr = try {
            checklistAdapter.toJson(checklistItems)
        } catch (_: Exception) {
            "[]"
        }

        val trimmedCategory = categoryName.trim()
        val t = Task(
            id = loadedTask?.id ?: 0,
            title = title.trim(),
            description = description.trim(),
            notes = notes.trim(),
            dueDate = calendarDate.timeInMillis,
            hasTime = hasTime,
            startTime = startMillis,
            endTime = endMillis,
            priority = priority,
            categoryName = trimmedCategory,
            colorHex = if (trimmedCategory.isBlank()) "#FFD642" else categoryColorHex,
            repeatRule = repeatRule,
            repeatInterval = repeatInterval,
            reminderOffsetMinutes = reminderOffsetMinutes,
            vibrationEnabled = vibrationEnabled,
            customSound = if (customSound == "DEFAULT") null else customSound,
            checklistJson = checklistJsonStr,
            isCompleted = loadedTask?.isCompleted ?: false,
            isArchived = loadedTask?.isArchived ?: false,
            lastReminderTime = loadedTask?.lastReminderTime ?: 0L,
            createdDate = loadedTask?.createdDate ?: System.currentTimeMillis(),
            updatedDate = System.currentTimeMillis()
        )

        if (loadedTask != null) {
            viewModel.updateTask(t)
        } else {
            viewModel.insertTask(t)
        }
        onNavigateBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(taskyColors.navBar)
            ) {
                HorizontalDivider(color = taskyColors.hairlineSoft)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TaskyOutlinedButton(
                        text = "Cancel",
                        onClick = onNavigateBack,
                        modifier = Modifier.weight(0.42f)
                    )
                    TaskyPrimaryButton(
                        text = "Save",
                        onClick = { saveTaskAndExit() },
                        enabled = title.isNotBlank(),
                        modifier = Modifier.weight(0.58f)
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            TaskyStaggeredReveal(index = 0) {
                TaskyScreenHeader(
                    eyebrow = if (isEditing) "Update plan" else "New plan",
                    title = if (isEditing) "Edit task" else "Add task",
                    trailing = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                )
            }

            // Title & Description Card
            TaskyStaggeredReveal(index = 1) {
                TaskyCard {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Task title") },
                        placeholder = { Text("What do you need to do?") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = taskyTextFieldColors(accentColor)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        placeholder = { Text("Short details...") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = taskyTextFieldColors(accentColor)
                    )
                }
            }

            // Category Card
            TaskyStaggeredReveal(index = 2) {
                TaskyCard {
                    TaskySectionHeader(title = "Category")
                    Spacer(modifier = Modifier.height(12.dp))

                    val selectedHeroColor = categoryColorFor(
                        categoryName.ifBlank { null },
                        fallbackHex = categoryColorHex
                    )
                    // Hero preview card above chips
                    TaskyCard(
                        containerColor = taskyColors.cardSubtle,
                        borderColor = selectedHeroColor.copy(alpha = 0.35f),
                        cornerRadius = 20.dp,
                        contentPadding = PaddingValues(vertical = 18.dp, horizontal = 16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AnimatedContent(
                            targetState = categoryName,
                            transitionSpec = {
                                if (animationsEnabled) {
                                    (scaleIn(
                                        initialScale = 0.78f,
                                        animationSpec = spring(
                                            dampingRatio = 0.65f,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    ) + fadeIn(tween(220)))
                                        .togetherWith(scaleOut(targetScale = 0.86f, animationSpec = tween(150)) + fadeOut(tween(150)))
                                } else {
                                    fadeIn(tween(0)).togetherWith(fadeOut(tween(0)))
                                }
                            },
                            label = "category_hero_swap",
                            modifier = Modifier.fillMaxWidth()
                        ) { currentCat ->
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                CategoryIcon(
                                    categoryName = currentCat.ifBlank { null },
                                    size = 96.dp,
                                    animated = true
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = currentCat.ifBlank { "No category" },
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val isSelected = categoryName == cat.name
                            val catColor = try {
                                Color(android.graphics.Color.parseColor(cat.colorHex))
                            } catch (_: Exception) {
                                accentColor
                            }
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) catColor.copy(alpha = 0.22f) else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) catColor else taskyColors.hairlineSoft,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            categoryName = ""
                                            categoryColorHex = "#FFD642"
                                        } else {
                                            categoryName = cat.name
                                            categoryColorHex = cat.colorHex
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CategoryIcon(
                                    categoryName = cat.name,
                                    size = 20.dp,
                                    animated = false
                                )
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) catColor else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Priority Card
            TaskyStaggeredReveal(index = 3) {
                TaskyCard {
                    TaskySectionHeader(title = "Priority")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val priorities = listOf(
                            "LOW" to "Low",
                            "MEDIUM" to "Medium",
                            "HIGH" to "High",
                            "CRITICAL" to "Critical"
                        )
                        priorities.forEach { (key, label) ->
                            val isSelected = priority == key
                            val pColor = when (key) {
                                "CRITICAL" -> DangerCrimson
                                "HIGH" -> BrandAmber
                                "MEDIUM" -> taskyColors.winGreen
                                else -> InfoBlue
                            }

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) pColor.copy(alpha = 0.22f) else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) pColor else taskyColors.hairlineSoft,
                                        shape = CircleShape
                                    )
                                    .clickable { priority = key }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) pColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Schedule Card
            TaskyStaggeredReveal(index = 4) {
                TaskyCard {
                    TaskySectionHeader(title = "Schedule")
                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        selectedDate.set(Calendar.YEAR, year)
                                        selectedDate.set(Calendar.MONTH, month)
                                        selectedDate.set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                        val temp = Calendar.getInstance()
                                        temp.timeInMillis = selectedDate.timeInMillis
                                        selectedDate = temp
                                    },
                                    selectedDate.get(Calendar.YEAR),
                                    selectedDate.get(Calendar.MONTH),
                                    selectedDate.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TaskyIconBadge(
                                icon = Icons.Filled.CalendarMonth,
                                tint = accentColor,
                                contentDescription = "Date"
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Date", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            text = dateFormat.format(selectedDate.time),
                            style = MaterialTheme.typography.labelLarge.tnum(),
                            color = accentColor
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = taskyColors.hairlineSoft)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TaskyIconBadge(
                                icon = Icons.Filled.AccessTime,
                                tint = accentColor,
                                contentDescription = "Time"
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Specific time", style = MaterialTheme.typography.titleMedium)
                        }
                        TaskySwitch(
                            checked = hasTime,
                            onCheckedChange = { hasTime = it },
                            accentColor = accentColor
                        )
                    }

                    AnimatedVisibility(
                        visible = hasTime,
                        enter = expandVertically(tween(if (animationsEnabled) 220 else 0)) +
                            fadeIn(tween(if (animationsEnabled) 220 else 0)),
                        exit = shrinkVertically(tween(if (animationsEnabled) 180 else 0)) +
                            fadeOut(tween(if (animationsEnabled) 140 else 0))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = taskyColors.hairlineSoft)
                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        TimePickerDialog(
                                            context,
                                            { _, hourOfDay, minute ->
                                                val temp = Calendar.getInstance().apply {
                                                    timeInMillis = selectedStartTime.timeInMillis
                                                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                                                    set(Calendar.MINUTE, minute)
                                                    set(Calendar.SECOND, 0)
                                                    set(Calendar.MILLISECOND, 0)
                                                }
                                                selectedStartTime = temp
                                                if (selectedEndTime.before(temp)) {
                                                    selectedEndTime = (temp.clone() as Calendar).apply {
                                                        add(Calendar.HOUR_OF_DAY, 1)
                                                    }
                                                }
                                            },
                                            selectedStartTime.get(Calendar.HOUR_OF_DAY),
                                            selectedStartTime.get(Calendar.MINUTE),
                                            false
                                        ).show()
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Start time", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = timeFormat.format(selectedStartTime.time),
                                    style = MaterialTheme.typography.labelLarge.tnum(),
                                    color = accentColor
                                )
                            }

                            HorizontalDivider(color = taskyColors.hairlineSoft)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        TimePickerDialog(
                                            context,
                                            { _, hourOfDay, minute ->
                                                val temp = Calendar.getInstance().apply {
                                                    timeInMillis = selectedEndTime.timeInMillis
                                                    set(Calendar.HOUR_OF_DAY, hourOfDay)
                                                    set(Calendar.MINUTE, minute)
                                                    set(Calendar.SECOND, 0)
                                                    set(Calendar.MILLISECOND, 0)
                                                }
                                                selectedEndTime = temp
                                            },
                                            selectedEndTime.get(Calendar.HOUR_OF_DAY),
                                            selectedEndTime.get(Calendar.MINUTE),
                                            false
                                        ).show()
                                    }
                                    .padding(vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("End time", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = timeFormat.format(selectedEndTime.time),
                                    style = MaterialTheme.typography.labelLarge.tnum(),
                                    color = accentColor
                                )
                            }
                        }
                    }
                }
            }

            // Repeat Card
            TaskyStaggeredReveal(index = 5) {
                TaskyCard {
                    TaskySectionHeader(title = "Repeat")
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Repeat interval", style = MaterialTheme.typography.bodyLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { if (repeatInterval > 1) repeatInterval-- }) {
                                Icon(Icons.Filled.RemoveCircleOutline, contentDescription = "Decrease", tint = accentColor)
                            }
                            Text(
                                text = repeatInterval.toString(),
                                style = MaterialTheme.typography.titleMedium.tnum(FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(onClick = { repeatInterval++ }) {
                                Icon(Icons.Filled.AddCircleOutline, contentDescription = "Increase", tint = accentColor)
                            }
                        }
                    }

                    HorizontalDivider(color = taskyColors.hairlineSoft)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val cycles = listOf(
                            "NONE" to "No repeat",
                            "DAILY" to "Daily",
                            "WEEKDAYS" to "Weekdays",
                            "WEEKENDS" to "Weekends",
                            "WEEKLY" to "Weekly",
                            "MONTHLY" to "Monthly",
                            "YEARLY" to "Yearly",
                            "CUSTOM_X_DAYS" to "X days"
                        )
                        cycles.forEach { (key, label) ->
                            val isSelected = repeatRule == key
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) accentColor else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accentColor else taskyColors.hairlineSoft,
                                        shape = CircleShape
                                    )
                                    .clickable { repeatRule = key }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) OnGoldDark else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Reminder Card
            TaskyStaggeredReveal(index = 6) {
                TaskyCard {
                    TaskySectionHeader(title = "Reminder")
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Alert timing", style = MaterialTheme.typography.labelMedium, color = taskyColors.textSecondary)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val offsets = listOf(
                            -1 to "No alert",
                            0 to "At event time",
                            5 to "5 min before",
                            10 to "10 min before",
                            15 to "15 min before",
                            30 to "30 min before",
                            60 to "1 hour before"
                        )
                        offsets.forEach { (mins, label) ->
                            val isSelected = reminderOffsetMinutes == mins
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) accentColor else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accentColor else taskyColors.hairlineSoft,
                                        shape = CircleShape
                                    )
                                    .clickable { reminderOffsetMinutes = mins }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) OnGoldDark else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = taskyColors.hairlineSoft)
                    Spacer(modifier = Modifier.height(12.dp))

                    Text("Alert sound", style = MaterialTheme.typography.labelMedium, color = taskyColors.textSecondary)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val standardKeys = listOf("DEFAULT", "NOTIFICATION", "ALARM", "RINGTONE", "SILENT")
                        val currentSoundVal = customSound ?: "DEFAULT"

                        val soundOptions = mutableListOf(
                            "DEFAULT" to "Default",
                            "NOTIFICATION" to "Beep",
                            "ALARM" to "Alarm",
                            "RINGTONE" to "Ringtone",
                            "SILENT" to "Silent"
                        )

                        if (currentSoundVal !in standardKeys) {
                            val displayName = try {
                                val uri = Uri.parse(currentSoundVal)
                                val ringtone = RingtoneManager.getRingtone(context, uri)
                                ringtone?.getTitle(context) ?: "Custom sound"
                            } catch (_: Exception) {
                                "Custom sound"
                            }
                            soundOptions.add(currentSoundVal to displayName)
                        }

                        soundOptions.forEach { (key, label) ->
                            val isSelected = currentSoundVal == key
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) accentColor else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accentColor else taskyColors.hairlineSoft,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        customSound = key
                                        try {
                                            val uri = if (key.startsWith("content://") || key.startsWith("android.resource://")) {
                                                Uri.parse(key)
                                            } else {
                                                when (key) {
                                                    "ALARM" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                                    "RINGTONE" -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                                                    "SILENT" -> null
                                                    else -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                                                }
                                            }
                                            if (uri != null) {
                                                val ringtone = RingtoneManager.getRingtone(context, uri)
                                                ringtone?.play()
                                                android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                                                    try {
                                                        if (ringtone?.isPlaying == true) {
                                                            ringtone.stop()
                                                        }
                                                    } catch (_: Exception) {}
                                                }, 1500)
                                            }
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) OnGoldDark else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f), shape = CircleShape)
                                .border(1.dp, accentColor.copy(alpha = 0.45f), shape = CircleShape)
                                .clickable {
                                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Alert Sound")
                                        val currentUri = try { Uri.parse(currentSoundVal) } catch (_: Exception) { null }
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                    }
                                    ringtonePickerLauncher.launch(intent)
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Choose custom",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = taskyColors.hairlineSoft)
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Vibration alert", style = MaterialTheme.typography.bodyLarge)
                        TaskySwitch(
                            checked = vibrationEnabled,
                            onCheckedChange = { vibrationEnabled = it },
                            accentColor = accentColor
                        )
                    }
                }
            }

            // Subtasks Card
            TaskyStaggeredReveal(index = 7) {
                TaskyCard {
                    TaskySectionHeader(title = "Subtasks")
                    Spacer(modifier = Modifier.height(10.dp))

                    checklistItems.forEachIndexed { index, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Checkbox(
                                    checked = item.isChecked,
                                    onCheckedChange = { checked ->
                                        checklistItems = checklistItems.mapIndexed { i, old ->
                                            if (i == index) old.copy(isChecked = checked) else old
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(
                                        checkedColor = accentColor,
                                        checkmarkColor = OnGoldDark
                                    )
                                )
                                Text(item.text, style = MaterialTheme.typography.bodyMedium)
                            }
                            IconButton(onClick = {
                                checklistItems = checklistItems.filterIndexed { i, _ -> i != index }
                            }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Delete item", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newChecklistItemText,
                            onValueChange = { newChecklistItemText = it },
                            placeholder = { Text("Add subtask...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(20.dp),
                            colors = taskyTextFieldColors(accentColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (newChecklistItemText.isNotBlank()) {
                                    checklistItems = checklistItems + ChecklistItem(
                                        id = UUID.randomUUID().toString(),
                                        text = newChecklistItemText.trim(),
                                        isChecked = false
                                    )
                                    newChecklistItemText = ""
                                }
                            },
                            shape = CircleShape,
                            modifier = Modifier.height(50.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = OnGoldDark
                            )
                        ) {
                            Text("Add", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            // Notes Card
            TaskyStaggeredReveal(index = 8) {
                TaskyCard {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Additional notes") },
                        placeholder = { Text("Type any extra details or links...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(104.dp),
                        shape = RoundedCornerShape(20.dp),
                        colors = taskyTextFieldColors(accentColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
