package com.example.ui.legacy.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.TaskViewModel
import com.example.ui.legacy.theme.*
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarScreen(
    viewModel: TaskViewModel,
    onNavigateToHome: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToTaskDetails: (Int) -> Unit
) {
    val tasks by viewModel.tasks.collectAsState()
    val firstDayPref by viewModel.firstDayOfWeek.collectAsState()
    val accentColor = MaterialTheme.colorScheme.primary
    val taskyColors = LocalTaskyColors.current

    var selectedCal by remember { mutableStateOf(Calendar.getInstance()) }
    var currentViewMonthCal by remember { mutableStateOf(Calendar.getInstance().apply { set(Calendar.DAY_OF_MONTH, 1) }) }

    val monthYearFormat = remember { SimpleDateFormat("MMMM yyyy", Locale.getDefault()) }
    val dayFormat = remember { SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()) }

    val selectedMillis = selectedCal.timeInMillis

    fun jumpToToday() {
        selectedCal = Calendar.getInstance()
        currentViewMonthCal = Calendar.getInstance().apply {
            time = selectedCal.time
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }

    val daysInMonth = currentViewMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val firstDayOfWeekInMonth = currentViewMonthCal.get(Calendar.DAY_OF_WEEK)

    val shift = if (firstDayPref == 2) {
        (firstDayOfWeekInMonth - Calendar.MONDAY + 7) % 7
    } else {
        (firstDayOfWeekInMonth - Calendar.SUNDAY + 7) % 7
    }

    val calendarCells = remember(currentViewMonthCal, shift, firstDayPref) {
        val cells = mutableListOf<CalendarDateCell>()
        val prevMonthCal = (currentViewMonthCal.clone() as Calendar).apply {
            add(Calendar.MONTH, -1)
        }
        val maxDaysPrevMonth = prevMonthCal.getActualMaximum(Calendar.DAY_OF_MONTH)
        for (i in shift - 1 downTo 0) {
            val cellCal = (prevMonthCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, maxDaysPrevMonth - i)
            }
            cells.add(CalendarDateCell(cellCal.get(Calendar.DAY_OF_MONTH), cellCal, isCurrentMonth = false))
        }

        for (i in 1..daysInMonth) {
            val cellCal = (currentViewMonthCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, i)
            }
            cells.add(CalendarDateCell(i, cellCal, isCurrentMonth = true))
        }

        val nextMonthCal = (currentViewMonthCal.clone() as Calendar).apply {
            add(Calendar.MONTH, 1)
        }
        val remainingCells = 42 - cells.size
        for (i in 1..remainingCells) {
            val cellCal = (nextMonthCal.clone() as Calendar).apply {
                set(Calendar.DAY_OF_MONTH, i)
            }
            cells.add(CalendarDateCell(i, cellCal, isCurrentMonth = false))
        }
        cells
    }

    val dailyTasks = remember(tasks, selectedMillis) {
        tasks.filter {
            val taskCal = Calendar.getInstance().apply { timeInMillis = if (it.hasTime) it.startTime else it.dueDate }
            val selCal = Calendar.getInstance().apply { timeInMillis = selectedMillis }
            taskCal.get(Calendar.YEAR) == selCal.get(Calendar.YEAR) &&
                taskCal.get(Calendar.DAY_OF_YEAR) == selCal.get(Calendar.DAY_OF_YEAR) &&
                !it.isArchived
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            TaskyBottomBar(
                currentTab = TaskyTab.CALENDAR,
                onNavigateToHome = onNavigateToHome,
                onNavigateToCalendar = {},
                onNavigateToTasks = onNavigateToTasks
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .statusBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            TaskyStaggeredReveal(index = 0) {
                TaskyScreenHeader(
                    eyebrow = "Schedule",
                    title = "Calendar",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            IconButton(onClick = onNavigateToHome) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            IconButton(onClick = { jumpToToday() }) {
                                Icon(Icons.Filled.Today, contentDescription = "Today", tint = accentColor)
                            }
                            IconButton(onClick = onNavigateToSettings) {
                                Icon(
                                    Icons.Filled.Settings,
                                    contentDescription = "Settings",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Month Card
            TaskyStaggeredReveal(index = 1) {
                TaskyCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = {
                            val prev = currentViewMonthCal.clone() as Calendar
                            prev.add(Calendar.MONTH, -1)
                            currentViewMonthCal = prev
                        }) {
                            Icon(
                                Icons.Filled.ChevronLeft,
                                contentDescription = "Previous month",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = monthYearFormat.format(currentViewMonthCal.time),
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        IconButton(onClick = {
                            val next = currentViewMonthCal.clone() as Calendar
                            next.add(Calendar.MONTH, 1)
                            currentViewMonthCal = next
                        }) {
                            Icon(
                                Icons.Filled.ChevronRight,
                                contentDescription = "Next month",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val weekdays = if (firstDayPref == 2) {
                        listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
                    } else {
                        listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
                    }

                    Row(modifier = Modifier.fillMaxWidth()) {
                        weekdays.forEach { day ->
                            Text(
                                text = day,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyVerticalGrid(
                        columns = GridCells.Fixed(7),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(264.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        items(calendarCells) { cell ->
                            val isSelected = remember(selectedMillis, cell.calendar) {
                                val sel = Calendar.getInstance().apply { timeInMillis = selectedMillis }
                                cell.calendar.get(Calendar.YEAR) == sel.get(Calendar.YEAR) &&
                                    cell.calendar.get(Calendar.DAY_OF_YEAR) == sel.get(Calendar.DAY_OF_YEAR)
                            }

                            val isToday = remember(cell.calendar) {
                                val today = Calendar.getInstance()
                                cell.calendar.get(Calendar.YEAR) == today.get(Calendar.YEAR) &&
                                    cell.calendar.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
                            }

                            val dayTasks = remember(tasks, cell.calendar) {
                                tasks.filter {
                                    val taskCal = Calendar.getInstance().apply { timeInMillis = if (it.hasTime) it.startTime else it.dueDate }
                                    taskCal.get(Calendar.YEAR) == cell.calendar.get(Calendar.YEAR) &&
                                        taskCal.get(Calendar.DAY_OF_YEAR) == cell.calendar.get(Calendar.DAY_OF_YEAR) &&
                                        !it.isArchived
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .clip(CircleShape)
                                    .background(
                                        color = if (isSelected) accentColor else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .border(
                                        width = if (isToday && !isSelected) 1.5.dp else 0.dp,
                                        color = if (isToday && !isSelected) accentColor else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        selectedCal = cell.calendar
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = cell.day.toString(),
                                        style = MaterialTheme.typography.bodyMedium.tnum(
                                            if (isSelected || isToday) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = when {
                                            isSelected -> OnGoldDark
                                            cell.isCurrentMonth -> MaterialTheme.colorScheme.onSurface
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        }
                                    )

                                    if (dayTasks.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Box(
                                            modifier = Modifier
                                                .size(5.dp)
                                                .background(
                                                    color = if (isSelected) OnGoldDark else BrandAmber,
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

            Spacer(modifier = Modifier.height(16.dp))

            TaskyStaggeredReveal(index = 2) {
                TaskySectionHeader(
                    title = dayFormat.format(selectedCal.time),
                    trailingText = if (dailyTasks.isEmpty()) "Free day" else "${dailyTasks.size} tasks"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (dailyTasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    TaskyCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TaskyIconBadge(
                                icon = Icons.Filled.EventNote,
                                tint = accentColor,
                                contentDescription = "Empty"
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "No reminders. Enjoy the calm.",
                                color = taskyColors.textSecondary,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    itemsIndexed(dailyTasks, key = { _, t -> t.id }) { idx, task ->
                        TaskyStaggeredReveal(index = idx) {
                            TaskDashboardItem(
                                task = task,
                                accentColor = accentColor,
                                onCheckedChange = { viewModel.toggleTaskCompletion(task) },
                                onClick = { onNavigateToTaskDetails(task.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

data class CalendarDateCell(
    val day: Int,
    val calendar: Calendar,
    val isCurrentMonth: Boolean
)
