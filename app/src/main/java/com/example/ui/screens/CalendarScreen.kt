package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChecklistItem
import com.example.data.model.Task
import com.example.ui.TaskViewModel
import com.example.ui.theme.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun CalendarScreen(
    viewModel: TaskViewModel,
    onNavigateToHome: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCreateTask: () -> Unit = {},
    onNavigateToTaskDetails: (Int) -> Unit
) {
    val tasks by viewModel.tasks.collectAsState()
    val firstDayPref by viewModel.firstDayOfWeek.collectAsState()
    val timeFormat24h by viewModel.timeFormat24h.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val availableUpdateIsBeta by viewModel.availableUpdateIsBeta.collectAsState()

    val accentColor = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val taskyColors = LocalTaskyColors.current

    var selectedCal by remember { mutableStateOf(Calendar.getInstance()) }
    var showMenu by remember { mutableStateOf(false) }

    val monthYearFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val dayNameFormat = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    val timePattern = if (timeFormat24h) "HH:mm" else "h:mm a"
    val timeFormat = remember(timePattern) { SimpleDateFormat(timePattern, Locale.getDefault()) }

    val moshi = remember { Moshi.Builder().add(KotlinJsonAdapterFactory()).build() }
    val checklistAdapter = remember {
        val type = Types.newParameterizedType(List::class.java, ChecklistItem::class.java)
        moshi.adapter<List<ChecklistItem>>(type)
    }

    // Build 7-day week strip containing selectedCal, respecting firstDayOfWeek setting
    val weekDays = remember(selectedCal.timeInMillis, firstDayPref) {
        val start = (selectedCal.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val targetFirst = if (firstDayPref == 2) Calendar.MONDAY else Calendar.SUNDAY
        val dow = start.get(Calendar.DAY_OF_WEEK)
        val delta = (dow - targetFirst + 7) % 7
        start.add(Calendar.DAY_OF_YEAR, -delta)
        (0..6).map { offset ->
            (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
        }
    }

    val isSelectedToday = remember(selectedCal.timeInMillis) {
        val today = Calendar.getInstance()
        selectedCal.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
            selectedCal.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    }

    val dailyTasks = remember(tasks, selectedCal.timeInMillis) {
        tasks.filter {
            val taskCal = Calendar.getInstance().apply {
                timeInMillis = if (it.hasTime) it.startTime else it.dueDate
            }
            taskCal.get(Calendar.YEAR) == selectedCal.get(Calendar.YEAR) &&
                taskCal.get(Calendar.DAY_OF_YEAR) == selectedCal.get(Calendar.DAY_OF_YEAR) &&
                !it.isArchived
        }.sortedBy { if (it.hasTime) it.startTime else it.dueDate }
    }

    val nowMillis = System.currentTimeMillis()
    val nextUpcomingId = remember(dailyTasks, nowMillis) {
        dailyTasks.firstOrNull { !it.isCompleted && (if (it.hasTime) it.startTime else it.dueDate) >= nowMillis }?.id
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(taskyColors.screenBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            // Top bar: back circle, centered Calendar title, 3-dot more circle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaskyIconCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onNavigateToHome
                )
                Text(
                    text = "Calendar",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = taskyColors.ink
                )
                Box {
                    TaskyIconCircleButton(
                        icon = Icons.Rounded.MoreVert,
                        contentDescription = "Calendar options",
                        onClick = { showMenu = true }
                    )
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Jump to today") },
                            onClick = {
                                selectedCal = Calendar.getInstance()
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Previous month") },
                            onClick = {
                                selectedCal = (selectedCal.clone() as Calendar).apply { add(Calendar.MONTH, -1) }
                                showMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Next month") },
                            onClick = {
                                selectedCal = (selectedCal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                                showMenu = false
                            }
                        )
                    }
                }
            }

            // Month + year centered with subtle prev/next week arrows
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = {
                    selectedCal = (selectedCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -7) }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Previous week",
                        tint = taskyColors.muted
                    )
                }
                Text(
                    text = monthYearFormat.format(selectedCal.time),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = taskyColors.muted
                )
                IconButton(onClick = {
                    selectedCal = (selectedCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }
                }) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = "Next week",
                        tint = taskyColors.muted
                    )
                }
            }

            // Horizontal week strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                weekDays.forEach { dayCal ->
                    val isSelected = dayCal.get(Calendar.YEAR) == selectedCal.get(Calendar.YEAR) &&
                        dayCal.get(Calendar.DAY_OF_YEAR) == selectedCal.get(Calendar.DAY_OF_YEAR)
                    val hasTask = tasks.any {
                        val tc = Calendar.getInstance().apply {
                            timeInMillis = if (it.hasTime) it.startTime else it.dueDate
                        }
                        tc.get(Calendar.YEAR) == dayCal.get(Calendar.YEAR) &&
                            tc.get(Calendar.DAY_OF_YEAR) == dayCal.get(Calendar.DAY_OF_YEAR) &&
                            !it.isArchived
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (isSelected) accentColor else Color.Transparent)
                            .clickable { selectedCal = dayCal }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = dayNameFormat.format(dayCal.time).take(3),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp
                            ),
                            color = if (isSelected) onAccent.copy(alpha = 0.85f) else taskyColors.muted,
                            maxLines = 1
                        )
                        Text(
                            text = dayCal.get(Calendar.DAY_OF_MONTH).toString(),
                            style = MaterialTheme.typography.titleMedium.tnum(FontWeight.ExtraBold),
                            color = if (isSelected) onAccent else taskyColors.ink
                        )
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .background(
                                    color = when {
                                        !hasTask -> Color.Transparent
                                        isSelected -> onAccent
                                        else -> accentColor
                                    },
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Big white/card 32dp-radius timeline panel
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
                color = taskyColors.card
            ) {
                if (dailyTasks.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .background(taskyColors.primaryTint, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EventNote,
                                    contentDescription = "No events",
                                    tint = accentColor,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = "No reminders. Enjoy the calm.",
                                style = MaterialTheme.typography.titleMedium,
                                color = taskyColors.muted
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 22.dp, bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (isSelectedToday) {
                            item(key = "now_marker") {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (taskyColors.isDark) taskyColors.ink else TaskyInkLight
                                    ) {
                                        Text(
                                            text = timeFormat.format(Date(nowMillis)),
                                            style = MaterialTheme.typography.labelSmall.tnum(FontWeight.Bold),
                                            color = if (taskyColors.isDark) TaskyInkLight else Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                    HorizontalDivider(
                                        modifier = Modifier.weight(1f),
                                        thickness = 1.5.dp,
                                        color = if (taskyColors.isDark) taskyColors.ink else TaskyInkLight
                                    )
                                }
                            }
                        }

                        itemsIndexed(dailyTasks, key = { _, t -> t.id }) { _, task ->
                            val isNextUpcoming = task.id == nextUpcomingId
                            val cardColor = if (isNextUpcoming) {
                                accentColor
                            } else {
                                pastelColorForCategory(task.categoryName.ifBlank { "Task" })
                            }
                            val textColor = if (isNextUpcoming) onAccent else PastelInk
                            val subTextColor = if (isNextUpcoming) onAccent.copy(alpha = 0.85f) else PastelInk.copy(alpha = 0.72f)
                            val isOverdue = !task.isCompleted && (if (task.hasTime) task.startTime else task.dueDate) < nowMillis
                            val subtaskCount = remember(task.checklistJson) {
                                try {
                                    checklistAdapter.fromJson(task.checklistJson)?.size ?: 0
                                } catch (_: Exception) {
                                    0
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                // Time label column
                                Text(
                                    text = if (task.hasTime) timeFormat.format(Date(task.startTime)) else "All day",
                                    style = MaterialTheme.typography.labelSmall.tnum(FontWeight.Bold),
                                    color = taskyColors.muted,
                                    modifier = Modifier
                                        .width(64.dp)
                                        .padding(top = 14.dp),
                                    maxLines = 1
                                )

                                // Colored timeline card
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(cardColor, RoundedCornerShape(22.dp))
                                        .clickable { onNavigateToTaskDetails(task.id) }
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontSize = 16.sp,
                                            fontWeight = FontWeight.ExtraBold
                                        ),
                                        color = textColor,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AccessTime,
                                            contentDescription = null,
                                            tint = subTextColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        val rangeStr = if (task.hasTime) {
                                            "${timeFormat.format(Date(task.startTime))} - ${timeFormat.format(Date(task.endTime))}"
                                        } else {
                                            "Anytime"
                                        }
                                        Text(
                                            text = "$rangeStr · ${task.categoryName.ifBlank { "Task" }}",
                                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                            color = subTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    // Status chips row
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (task.isCompleted) {
                                            Surface(shape = CircleShape, color = TaskyInkLight) {
                                                Text(
                                                    text = "Done",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = Color.White,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                                )
                                            }
                                        } else if (isOverdue) {
                                            Surface(shape = CircleShape, color = Color.White) {
                                                Text(
                                                    text = "Overdue",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = TaskyDangerText,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        if (task.repeatRule != "NONE") {
                                            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.72f)) {
                                                Text(
                                                    text = "Repeats ${task.repeatRule.lowercase()}",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = PastelInk,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                        if (subtaskCount > 0) {
                                            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.72f)) {
                                                Text(
                                                    text = "$subtaskCount subtasks",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                    color = PastelInk,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        TaskyFloatingBottomDock(
            currentTab = TaskyTab.CALENDAR,
            onNavigateToHome = onNavigateToHome,
            onNavigateToCalendar = {},
            onNavigateToTasks = onNavigateToTasks,
            onNavigateToSettings = onNavigateToSettings,
            onAddClick = onNavigateToCreateTask,
            modifier = Modifier.align(Alignment.BottomCenter),
            updateButton = if (availableUpdate != null) {
                {
                    TaskyUpdateFabButton(
                        versionName = availableUpdate!!.latestVersionName,
                        isBeta = availableUpdateIsBeta || availableUpdate!!.isPrerelease,
                        onClick = { viewModel.reopenUpdateDialog() }
                    )
                }
            } else null
        )
    }
}
