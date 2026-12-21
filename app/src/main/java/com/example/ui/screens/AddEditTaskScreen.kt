package com.example.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChecklistItem
import com.example.data.model.DefaultCategories
import com.example.data.model.Task
import com.example.ui.TaskViewModel
import com.example.ui.theme.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun AddEditTaskScreen(
    viewModel: TaskViewModel,
    taskId: Int?,
    initialDateMillis: Long? = null,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val rawCategories by viewModel.categories.collectAsState()
    val categories = remember(rawCategories) {
        rawCategories.distinctBy { it.name.trim().lowercase() }
    }
    val accentColor = MaterialTheme.colorScheme.primary
    val onAccentColor = MaterialTheme.colorScheme.onPrimary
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
    var selectedDate by remember(initialDateMillis) {
        mutableStateOf(
            Calendar.getInstance().apply {
                if (initialDateMillis != null && initialDateMillis > 0L) {
                    timeInMillis = initialDateMillis
                }
            }
        )
    }
    var hasTime by remember { mutableStateOf(false) }
    var selectedStartTime by remember {
        mutableStateOf(Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) })
    }
    var selectedEndTime by remember {
        mutableStateOf(Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 2) })
    }
    var priority by remember { mutableStateOf("MEDIUM") }
    var categoryName by remember { mutableStateOf("") }
    var categoryColorHex by remember { mutableStateOf("#7462DB") }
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
                        } catch (_: Exception) {
                        }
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
    val isStaticSelected = DefaultCategories.isReservedCategory(categoryName)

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
        val saveAsStatic = DefaultCategories.isReservedCategory(trimmedCategory)
        val now = System.currentTimeMillis()
        val createdTs = loadedTask?.createdDate ?: now
        val t = if (saveAsStatic) {
            Task(
                id = loadedTask?.id ?: 0,
                title = title.trim(),
                description = description.trim(),
                notes = notes.trim(),
                dueDate = createdTs,
                hasTime = false,
                startTime = 0L,
                endTime = 0L,
                priority = "MEDIUM",
                categoryName = DefaultCategories.STATIC_CATEGORY_NAME,
                colorHex = DefaultCategories.STATIC_COLOR_HEX,
                repeatRule = "NONE",
                repeatInterval = 1,
                reminderOffsetMinutes = -1,
                vibrationEnabled = vibrationEnabled,
                customSound = null,
                checklistJson = checklistJsonStr,
                isCompleted = loadedTask?.isCompleted ?: false,
                isArchived = loadedTask?.isArchived ?: false,
                isStatic = true,
                lastReminderTime = 0L,
                createdDate = createdTs,
                updatedDate = now
            )
        } else {
            Task(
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
                colorHex = if (trimmedCategory.isBlank()) "#7462DB" else categoryColorHex,
                repeatRule = repeatRule,
                repeatInterval = repeatInterval,
                reminderOffsetMinutes = reminderOffsetMinutes,
                vibrationEnabled = vibrationEnabled,
                customSound = if (customSound == "DEFAULT") null else customSound,
                checklistJson = checklistJsonStr,
                isCompleted = loadedTask?.isCompleted ?: false,
                isArchived = loadedTask?.isArchived ?: false,
                isStatic = false,
                lastReminderTime = loadedTask?.lastReminderTime ?: 0L,
                createdDate = createdTs,
                updatedDate = now
            )
        }

        if (loadedTask != null) {
            viewModel.updateTask(t)
        } else {
            viewModel.insertTask(t)
        }
        onNavigateBack()
    }

    Scaffold(
        containerColor = taskyColors.screenBg,
        bottomBar = {
            Surface(
                color = taskyColors.card,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = taskyColors.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .align(Alignment.CenterHorizontally)
                            .navigationBarsPadding()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaskyOutlineButton(
                            text = "Cancel",
                            onClick = onNavigateBack,
                            modifier = Modifier
                                .weight(0.4f)
                                .testTag("cancel_task_button")
                        )
                        TaskyPrimaryButton(
                            text = if (isEditing) "Update" else "Save",
                            onClick = { saveTaskAndExit() },
                            enabled = title.isNotBlank(),
                            modifier = Modifier
                                .weight(0.6f)
                                .testTag("save_task_button")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 600.dp)
                .padding(bottom = innerPadding.calculateBottomPadding())
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top Bar: Circle back button + centered title
            TaskyStaggeredReveal(index = 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    TaskyIconCircleButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = onNavigateBack,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .testTag("add_edit_back_button")
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.align(Alignment.Center)
                    ) {
                        Text(
                            text = if (isEditing) "Edit task" else "New task",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                            color = taskyColors.ink,
                            maxLines = 1
                        )
                    }
                }
            }

            // Title & Description Card
            TaskyStaggeredReveal(index = 1) {
                TaskyCard(cornerRadius = 28.dp) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Task title") },
                        placeholder = { Text("What do you need to do?") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_title_input"),
                        shape = RoundedCornerShape(18.dp),
                        colors = taskyTextFieldColors(accentColor)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        placeholder = { Text("Short details...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("task_description_input"),
                        shape = RoundedCornerShape(18.dp),
                        colors = taskyTextFieldColors(accentColor)
                    )
                }
            }

            // Category Card
            TaskyStaggeredReveal(index = 2) {
                TaskyCard(cornerRadius = 28.dp) {
                    TaskySectionLabel(text = "Category")
                    Spacer(modifier = Modifier.height(12.dp))

                    val selectedPastel = if (categoryName.isBlank()) {
                        taskyColors.primaryTint
                    } else {
                        pastelColorForCategory(categoryName)
                    }

                    // Pastel hero preview strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(selectedPastel)
                            .padding(vertical = 18.dp, horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = categoryName,
                            transitionSpec = {
                                if (animationsEnabled) {
                                    (scaleIn(
                                        initialScale = 0.8f,
                                        animationSpec = spring(
                                            dampingRatio = 0.65f,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    ) + fadeIn(tween(200)))
                                        .togetherWith(
                                            scaleOut(targetScale = 0.88f, animationSpec = tween(130)) +
                                                fadeOut(tween(130))
                                        )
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
                                CategoryPastelIcon(
                                    categoryName = currentCat.ifBlank { "General" },
                                    size = 76.dp,
                                    cornerRadius = 24.dp,
                                    backgroundColor = Color.White.copy(alpha = 0.72f)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = currentCat.ifBlank { "No category" },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (currentCat.isBlank()) taskyColors.ink else PastelInk
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        categories.forEach { cat ->
                            val isSelected = categoryName == cat.name
                            val pastelBg = pastelColorForCategory(cat.name)

                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) pastelBg else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) PastelInk.copy(alpha = 0.25f) else taskyColors.divider,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        if (isSelected) {
                                            categoryName = ""
                                            categoryColorHex = "#7462DB"
                                        } else {
                                            categoryName = cat.name
                                            categoryColorHex = cat.colorHex
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                CategoryPastelIcon(
                                    categoryName = cat.name,
                                    size = 24.dp,
                                    cornerRadius = 8.dp,
                                    backgroundColor = if (isSelected) Color.White.copy(alpha = 0.65f) else pastelBg
                                )
                                Text(
                                    text = cat.name,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (isSelected) PastelInk else taskyColors.ink,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Static Task Info Note (shown instead of Priority / Schedule / Repeat / Reminder)
            if (isStaticSelected) {
                TaskyCard(
                    cornerRadius = 24.dp,
                    containerColor = PastelStatic.copy(alpha = if (taskyColors.isDark) 0.16f else 0.75f),
                    borderColor = Color(0xFF607D8B).copy(alpha = 0.25f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(Color.White.copy(alpha = if (taskyColors.isDark) 0.12f else 0.85f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Static task note",
                                tint = Color(0xFF607D8B),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "Static tasks have no date, time or reminder. They stay saved here until you delete them.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (taskyColors.isDark) taskyColors.ink else Color(0xFF263238)
                        )
                    }
                }
            }

            // Priority Card
            if (!isStaticSelected) TaskyStaggeredReveal(index = 3) {
                TaskyCard(cornerRadius = 28.dp) {
                    TaskySectionLabel(text = "Priority")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val priorities = listOf(
                            Triple("LOW", "Low", PastelBlue),
                            Triple("MEDIUM", "Med", PastelGreen),
                            Triple("HIGH", "High", PastelYellow),
                            Triple("CRITICAL", "Urgent", PastelRosePink)
                        )
                        priorities.forEach { (key, label, pColor) ->
                            val isSelected = priority == key
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .heightIn(min = 44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) pColor else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) PastelInk.copy(alpha = 0.22f) else taskyColors.divider,
                                        shape = CircleShape
                                    )
                                    .clickable { priority = key }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold
                                    ),
                                    color = if (isSelected) PastelInk else taskyColors.inkSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Schedule Card
            if (!isStaticSelected) TaskyStaggeredReveal(index = 4) {
                TaskyCard(cornerRadius = 28.dp) {
                    TaskySectionLabel(text = "Schedule")
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                DatePickerDialog(
                                    context,
                                    { _, year, month, dayOfMonth ->
                                        val temp = (selectedDate.clone() as Calendar).apply {
                                            set(Calendar.YEAR, year)
                                            set(Calendar.MONTH, month)
                                            set(Calendar.DAY_OF_MONTH, dayOfMonth)
                                        }
                                        selectedDate = temp
                                    },
                                    selectedDate.get(Calendar.YEAR),
                                    selectedDate.get(Calendar.MONTH),
                                    selectedDate.get(Calendar.DAY_OF_MONTH)
                                ).show()
                            }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(taskyColors.primaryTint, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.CalendarMonth,
                                    contentDescription = "Date",
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                "Date",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = taskyColors.ink
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = taskyColors.cardSubtle
                        ) {
                            Text(
                                text = dateFormat.format(selectedDate.time),
                                style = MaterialTheme.typography.labelLarge.tnum(FontWeight.Bold),
                                color = accentColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    HorizontalDivider(color = taskyColors.divider)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(taskyColors.primaryTint, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Rounded.AccessTime,
                                    contentDescription = "Specific time",
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Text(
                                "Specific time",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = taskyColors.ink
                            )
                        }
                        TaskyToggle(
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
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(taskyColors.cardSubtle)
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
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
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Start time",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = taskyColors.ink
                                )
                                Text(
                                    text = timeFormat.format(selectedStartTime.time),
                                    style = MaterialTheme.typography.labelLarge.tnum(FontWeight.Bold),
                                    color = accentColor
                                )
                            }

                            HorizontalDivider(color = taskyColors.divider)

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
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
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "End time",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = taskyColors.ink
                                )
                                Text(
                                    text = timeFormat.format(selectedEndTime.time),
                                    style = MaterialTheme.typography.labelLarge.tnum(FontWeight.Bold),
                                    color = accentColor
                                )
                            }
                        }
                    }
                }
            }

            // Repeat Card
            if (!isStaticSelected) TaskyStaggeredReveal(index = 5) {
                TaskyCard(cornerRadius = 28.dp) {
                    TaskySectionLabel(text = "Repeat")
                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Repeat interval",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                            color = taskyColors.ink
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { if (repeatInterval > 1) repeatInterval-- },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(taskyColors.cardSubtle, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Remove,
                                        contentDescription = "Decrease repeat interval",
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Text(
                                text = repeatInterval.toString(),
                                style = MaterialTheme.typography.titleMedium.tnum(FontWeight.ExtraBold),
                                color = taskyColors.ink,
                                modifier = Modifier.widthIn(min = 24.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center
                            )
                            IconButton(
                                onClick = { repeatInterval++ },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(taskyColors.primaryTint, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Increase repeat interval",
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = taskyColors.divider)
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
                                    .heightIn(min = 40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) accentColor else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accentColor else taskyColors.divider,
                                        shape = CircleShape
                                    )
                                    .clickable { repeatRule = key }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (isSelected) onAccentColor else taskyColors.ink,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }

            // Reminder Card
            if (!isStaticSelected) TaskyStaggeredReveal(index = 6) {
                TaskyCard(cornerRadius = 28.dp) {
                    TaskySectionLabel(text = "Reminder")
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.NotificationsNone,
                            contentDescription = null,
                            tint = taskyColors.muted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Alert timing",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = taskyColors.textSecondary
                        )
                    }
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
                                    .heightIn(min = 40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) accentColor else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accentColor else taskyColors.divider,
                                        shape = CircleShape
                                    )
                                    .clickable { reminderOffsetMinutes = mins }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (isSelected) onAccentColor else taskyColors.ink,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = taskyColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = taskyColors.muted,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            "Alert sound",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = taskyColors.textSecondary
                        )
                    }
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
                                    .heightIn(min = 40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) accentColor else taskyColors.cardSubtle,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isSelected) accentColor else taskyColors.divider,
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
                                                    } catch (_: Exception) {
                                                    }
                                                }, 1500)
                                            }
                                        } catch (e: Exception) {
                                            e.printStackTrace()
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (isSelected) onAccentColor else taskyColors.ink,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 40.dp)
                                .clip(CircleShape)
                                .background(taskyColors.primaryTint, shape = CircleShape)
                                .border(1.dp, accentColor.copy(alpha = 0.4f), shape = CircleShape)
                                .clickable {
                                    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select Alert Sound")
                                        val currentUri = try {
                                            Uri.parse(currentSoundVal)
                                        } catch (_: Exception) {
                                            null
                                        }
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                    }
                                    ringtonePickerLauncher.launch(intent)
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Choose custom",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = accentColor,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = taskyColors.divider)
                    Spacer(modifier = Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Vibration,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                "Vibration alert",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = taskyColors.ink
                            )
                        }
                        TaskyToggle(
                            checked = vibrationEnabled,
                            onCheckedChange = { vibrationEnabled = it },
                            accentColor = accentColor
                        )
                    }
                }
            }

            // Subtasks Card
            TaskyStaggeredReveal(index = 7) {
                TaskyCard(cornerRadius = 28.dp) {
                    TaskySectionLabel(text = "Subtasks")
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        checklistItems.forEachIndexed { index, item ->
                            val rowBg = when (index % 3) {
                                0 -> taskyColors.primaryTint
                                1 -> PastelYellow.copy(alpha = if (taskyColors.isDark) 0.2f else 0.45f)
                                else -> PastelRosePink.copy(alpha = if (taskyColors.isDark) 0.2f else 0.45f)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(rowBg)
                                    .padding(start = 2.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    TaskyCircularCheckbox(
                                        checked = item.isChecked,
                                        onToggle = {
                                            checklistItems = checklistItems.mapIndexed { i, old ->
                                                if (i == index) old.copy(isChecked = !old.isChecked) else old
                                            }
                                        },
                                        accentColor = accentColor,
                                        uncheckedBorder = taskyColors.ink.copy(alpha = 0.4f),
                                        checkmarkColor = onAccentColor
                                    )
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None
                                        ),
                                        color = if (item.isChecked) taskyColors.muted else taskyColors.ink,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        checklistItems = checklistItems.filterIndexed { i, _ -> i != index }
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete subtask",
                                        tint = TaskyDanger,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = if (checklistItems.isEmpty()) 2.dp else 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newChecklistItemText,
                            onValueChange = { newChecklistItemText = it },
                            placeholder = { Text("Add subtask...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(18.dp),
                            colors = taskyTextFieldColors(accentColor)
                        )
                        TaskyPrimaryButton(
                            text = "Add",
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
                            enabled = newChecklistItemText.isNotBlank()
                        )
                    }
                }
            }

            // Notes Card
            TaskyStaggeredReveal(index = 8) {
                TaskyCard(cornerRadius = 28.dp) {
                    TaskySectionLabel(text = "Notes")
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        placeholder = { Text("Type any extra details or links...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 104.dp),
                        shape = RoundedCornerShape(18.dp),
                        colors = taskyTextFieldColors(accentColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
