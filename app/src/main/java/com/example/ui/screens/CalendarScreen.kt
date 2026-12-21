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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChecklistItem
import com.example.data.recurrence.RecurrenceHelper
import com.example.ui.TaskViewModel
import com.example.ui.theme.*
import com.example.util.RecurrenceUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.DateFormatSymbols
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: TaskViewModel,
    onNavigateToHome: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCreateTask: () -> Unit = {},
    onNavigateToCreateTaskWithDate: (Long) -> Unit = { onNavigateToCreateTask() },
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
    var showMonthPickerSheet by remember { mutableStateOf(false) }

    val monthYearFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val dayNameFormat = remember { SimpleDateFormat("EEE", Locale.getDefault()) }
    val addButtonDateFormat = remember { SimpleDateFormat("EEE, d MMM", Locale.getDefault()) }
    val timePattern = if (timeFormat24h) "HH:mm" else "h:mm a"
    val timeFormat = remember(timePattern) { SimpleDateFormat(timePattern, Locale.getDefault()) }

    val moshi = remember { Moshi.Builder().add(KotlinJsonAdapterFactory()).build() }
    val checklistAdapter = remember {
        val type = Types.newParameterizedType(List::class.java, ChecklistItem::class.java)
        moshi.adapter<List<ChecklistItem>>(type)
    }

    val nonStaticTasks = remember(tasks) { tasks.filter { !it.isStatic && !it.isArchived } }

    // Build 7-day week strip containing selectedCal, respecting firstDayOfWeek setting
    val weekDays = remember(selectedCal.timeInMillis, firstDayPref) {
        val start = RecurrenceUtils.startOfDay(selectedCal)
        val targetFirst = if (firstDayPref == 2) Calendar.MONDAY else Calendar.SUNDAY
        val dow = start.get(Calendar.DAY_OF_WEEK)
        val delta = (dow - targetFirst + 7) % 7
        start.add(Calendar.DAY_OF_YEAR, -delta)
        (0..6).map { offset ->
            (start.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, offset) }
        }
    }

    val isSelectedToday = remember(selectedCal.timeInMillis) {
        RecurrenceUtils.isSameDay(selectedCal, Calendar.getInstance())
    }
    val isSelectedPast = remember(selectedCal.timeInMillis) {
        RecurrenceUtils.isBeforeToday(selectedCal)
    }

    // Show repeating tasks ONLY on the single occurrence date stored in their row (never static tasks)
    val dailyTasks = remember(nonStaticTasks, selectedCal.timeInMillis) {
        nonStaticTasks.filter { RecurrenceHelper.isStoredOnDay(it, selectedCal) }
            .sortedBy {
                if (it.hasTime && it.startTime > 0L) {
                    val tc = Calendar.getInstance().apply { timeInMillis = it.startTime }
                    tc.get(Calendar.HOUR_OF_DAY) * 60 + tc.get(Calendar.MINUTE)
                } else {
                    24 * 60
                }
            }
    }

    val nowMillis = System.currentTimeMillis()
    val nextUpcomingId = remember(dailyTasks, nowMillis, isSelectedToday) {
        if (!isSelectedToday) null
        else dailyTasks.firstOrNull { !it.isCompleted && it.hasTime && it.startTime >= nowMillis }?.id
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

            // Clickable month + year button with dropdown chevron + prev/next week arrows
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        selectedCal = (selectedCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -7) }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ChevronLeft,
                        contentDescription = "Previous week",
                        tint = taskyColors.muted
                    )
                }

                Row(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { showMonthPickerSheet = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                        .testTag("calendar_month_picker_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = monthYearFormat.format(selectedCal.time),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = taskyColors.ink
                    )
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Open full month calendar",
                        tint = accentColor,
                        modifier = Modifier.size(20.dp)
                    )
                }

                IconButton(
                    onClick = {
                        selectedCal = (selectedCal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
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
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                weekDays.forEach { dayCal ->
                    val isSelected = RecurrenceUtils.isSameDay(dayCal, selectedCal)
                    val isToday = RecurrenceUtils.isSameDay(dayCal, Calendar.getInstance())
                    val hasTask = nonStaticTasks.any { RecurrenceHelper.isStoredOnDay(it, dayCal) }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(if (isSelected) accentColor else Color.Transparent)
                            .let {
                                if (isToday && !isSelected) {
                                    it.border(1.5.dp, accentColor.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
                                } else it
                            }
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

            // Add task pill button for selected date (or disabled hint for past dates)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isSelectedPast) {
                    Surface(
                        shape = CircleShape,
                        color = taskyColors.cardSubtle
                    ) {
                        Text(
                            text = "Pick today or a future date to add a task",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = taskyColors.muted,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    TaskyPrimaryButton(
                        text = "Add task for ${addButtonDateFormat.format(selectedCal.time)}",
                        icon = Icons.Rounded.Add,
                        onClick = {
                            onNavigateToCreateTaskWithDate(
                                RecurrenceUtils.startOfDay(selectedCal).timeInMillis
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("calendar_add_task_for_date_button")
                    )
                }
            }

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
                            val isOverdue = !task.isCompleted &&
                                !RecurrenceUtils.isRepeating(task) &&
                                (if (task.hasTime) task.startTime else task.dueDate) < nowMillis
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
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = task.title,
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            color = textColor,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (RecurrenceUtils.isRepeating(task)) {
                                            RepeatIconBadge(
                                                repeatRule = task.repeatRule,
                                                repeatInterval = task.repeatInterval,
                                                onColoredCard = true,
                                                iconSize = 15.dp
                                            )
                                        }
                                    }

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
                                        if (task.isCompleted && !RecurrenceUtils.isRepeating(task)) {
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
                                        if (RecurrenceUtils.isRepeating(task)) {
                                            Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.85f)) {
                                                Text(
                                                    text = RecurrenceUtils.repeatLabel(task.repeatRule, task.repeatInterval),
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
            onAddClick = {
                if (!isSelectedPast) {
                    onNavigateToCreateTaskWithDate(RecurrenceUtils.startOfDay(selectedCal).timeInMillis)
                } else {
                    onNavigateToCreateTask()
                }
            },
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

    if (showMonthPickerSheet) {
        ModalBottomSheet(
            onDismissRequest = { showMonthPickerSheet = false },
            containerColor = taskyColors.card,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            FullMonthPickerSheetContent(
                initialSelected = selectedCal,
                firstDayOfWeek = firstDayPref,
                tasks = nonStaticTasks,
                accentColor = accentColor,
                onAccent = onAccent,
                onSelectDate = { chosen ->
                    selectedCal = chosen
                    showMonthPickerSheet = false
                }
            )
        }
    }
}

@Composable
private fun FullMonthPickerSheetContent(
    initialSelected: Calendar,
    firstDayOfWeek: Int,
    tasks: List<com.example.data.model.Task>,
    accentColor: Color,
    onAccent: Color,
    onSelectDate: (Calendar) -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    var displayYear by remember(initialSelected) { mutableIntStateOf(initialSelected.get(Calendar.YEAR)) }
    var displayMonth by remember(initialSelected) { mutableIntStateOf(initialSelected.get(Calendar.MONTH)) }
    var showMonthYearGrid by remember { mutableStateOf(false) }

    val monthNames = remember { DateFormatSymbols(Locale.getDefault()).months.take(12) }
    val shortMonthNames = remember { DateFormatSymbols(Locale.getDefault()).shortMonths.take(12) }
    val targetFirst = if (firstDayOfWeek == 2) Calendar.MONDAY else Calendar.SUNDAY

    val weekdayHeaders = remember(targetFirst) {
        val shortWeekdays = DateFormatSymbols(Locale.getDefault()).shortWeekdays
        (0..6).map { offset ->
            val dow = ((targetFirst - 1 + offset) % 7) + 1
            shortWeekdays[dow].take(2)
        }
    }

    val today = remember { Calendar.getInstance() }

    val dayCells = remember(displayYear, displayMonth, targetFirst) {
        val firstOfMonth = Calendar.getInstance().apply {
            clear()
            set(displayYear, displayMonth, 1)
        }
        val dow = firstOfMonth.get(Calendar.DAY_OF_WEEK)
        val leadingEmpty = (dow - targetFirst + 7) % 7
        val daysInMonth = firstOfMonth.getActualMaximum(Calendar.DAY_OF_MONTH)
        val cells = mutableListOf<Calendar?>()
        repeat(leadingEmpty) { cells.add(null) }
        for (d in 1..daysInMonth) {
            cells.add(
                Calendar.getInstance().apply {
                    clear()
                    set(displayYear, displayMonth, d)
                }
            )
        }
        while (cells.size % 7 != 0) cells.add(null)
        cells
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header with prev/next arrows & tappable title toggling month/year grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    if (showMonthYearGrid) {
                        displayYear--
                    } else {
                        if (displayMonth == 0) {
                            displayMonth = 11
                            displayYear--
                        } else {
                            displayMonth--
                        }
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronLeft,
                    contentDescription = if (showMonthYearGrid) "Previous year" else "Previous month",
                    tint = taskyColors.ink
                )
            }

            Row(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable { showMonthYearGrid = !showMonthYearGrid }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = if (showMonthYearGrid) displayYear.toString() else "${monthNames[displayMonth]} $displayYear",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = taskyColors.ink
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (showMonthYearGrid) "Show calendar grid" else "Pick month and year",
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            IconButton(
                onClick = {
                    if (showMonthYearGrid) {
                        displayYear++
                    } else {
                        if (displayMonth == 11) {
                            displayMonth = 0
                            displayYear++
                        } else {
                            displayMonth++
                        }
                    }
                },
                modifier = Modifier.size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = if (showMonthYearGrid) "Next year" else "Next month",
                    tint = taskyColors.ink
                )
            }
        }

        if (showMonthYearGrid) {
            // Quick month grid (3x4)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (row in 0..3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        for (col in 0..2) {
                            val monthIdx = row * 3 + col
                            val isSelectedMonth = monthIdx == displayMonth
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (isSelectedMonth) accentColor else taskyColors.cardSubtle)
                                    .clickable {
                                        displayMonth = monthIdx
                                        showMonthYearGrid = false
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = shortMonthNames[monthIdx],
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = if (isSelectedMonth) onAccent else taskyColors.ink
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Weekday headers
            Row(modifier = Modifier.fillMaxWidth()) {
                weekdayHeaders.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = taskyColors.muted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Full month day grid
            val rows = dayCells.chunked(7)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                rows.forEach { week ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.forEach { cellCal ->
                            if (cellCal == null) {
                                Spacer(modifier = Modifier.weight(1f).height(48.dp))
                            } else {
                                val isSelected = RecurrenceUtils.isSameDay(cellCal, initialSelected)
                                val isToday = RecurrenceUtils.isSameDay(cellCal, today)
                                val hasTask = remember(tasks, cellCal.timeInMillis) {
                                    tasks.any { RecurrenceHelper.isStoredOnDay(it, cellCal) }
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .background(if (isSelected) accentColor else Color.Transparent)
                                        .let {
                                            if (isToday && !isSelected) {
                                                it.border(1.5.dp, accentColor, CircleShape)
                                            } else it
                                        }
                                        .clickable { onSelectDate(cellCal) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = cellCal.get(Calendar.DAY_OF_MONTH).toString(),
                                            style = MaterialTheme.typography.bodyMedium.tnum(
                                                if (isSelected || isToday) FontWeight.ExtraBold else FontWeight.SemiBold
                                            ),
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
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
    }
}
