package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import com.example.data.model.Task
import com.example.receiver.TaskAlarmScheduler
import com.example.ui.TaskViewModel
import com.example.ui.theme.*

@Composable
fun TasksScreen(
    viewModel: TaskViewModel,
    onNavigateToHome: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCreateTask: () -> Unit = {},
    onNavigateToTaskDetails: (Int) -> Unit,
    onNavigateToEditTask: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val tasks by viewModel.filteredTasks.collectAsState()
    val rawCategories by viewModel.categories.collectAsState()
    val categories = remember(rawCategories) {
        rawCategories.distinctBy { it.name.trim().lowercase() }
    }
    val timeFormat24h by viewModel.timeFormat24h.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val availableUpdateIsBeta by viewModel.availableUpdateIsBeta.collectAsState()

    val accentColor = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val taskyColors = LocalTaskyColors.current

    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()

    var longPressedTask by remember { mutableStateOf<Task?>(null) }

    val regularTasks = remember(tasks) { tasks.filter { !it.isStatic } }
    val staticTasks = remember(tasks) { tasks.filter { it.isStatic }.sortedByDescending { it.createdDate } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(taskyColors.screenBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaskyIconCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onNavigateToHome
                )
                Text(
                    text = "Tasks",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = taskyColors.ink
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Rounded search field
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.searchQuery.value = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search tasks, categories...", color = taskyColors.muted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Search", tint = accentColor) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Clear", tint = taskyColors.muted)
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = taskyTextFieldColors(accentColor)
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Filter pills (Static chip with pin icon MUST be first!)
            val filters = listOf(
                "STATIC" to "Static",
                "ALL" to "All",
                "TODAY" to "Today",
                "WEEK" to "This week",
                "MONTH" to "This month",
                "OVERDUE" to "Overdue",
                "COMPLETED" to "Done"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filters.forEach { (key, label) ->
                    val isSelected = selectedFilter == key
                    TaskyChip(
                        label = label,
                        leadingIcon = if (key == "STATIC") Icons.Rounded.PushPin else null,
                        containerColor = if (isSelected) {
                            if (key == "STATIC") Color(0xFF607D8B) else accentColor
                        } else {
                            taskyColors.card
                        },
                        contentColor = if (isSelected) Color.White else taskyColors.ink,
                        borderColor = if (isSelected) Color.Transparent else taskyColors.divider,
                        onClick = { viewModel.selectedFilter.value = key },
                        modifier = Modifier.testTag("filter_chip_${key.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Category chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val allCatsSelected = selectedCategory == null
                TaskyChip(
                    label = "All categories",
                    containerColor = if (allCatsSelected) taskyColors.ink else taskyColors.card,
                    contentColor = if (allCatsSelected) taskyColors.screenBg else taskyColors.muted,
                    borderColor = if (allCatsSelected) Color.Transparent else taskyColors.divider,
                    onClick = { viewModel.selectedCategory.value = null }
                )

                categories.forEach { cat ->
                    val isSelected = selectedCategory == cat.name
                    val pastel = pastelColorForCategory(cat.name)
                    val isStaticCat = cat.name.equals("Static", ignoreCase = true)
                    TaskyChip(
                        label = cat.name,
                        leadingIcon = if (isStaticCat) Icons.Rounded.PushPin else null,
                        containerColor = if (isSelected) pastel else taskyColors.card,
                        contentColor = if (isSelected) PastelInk else taskyColors.ink,
                        borderColor = if (isSelected) PastelInk.copy(alpha = 0.2f) else taskyColors.divider,
                        showDot = !isStaticCat,
                        dotColor = if (isSelected) PastelInk else pastel,
                        onClick = {
                            if (isStaticCat) {
                                viewModel.selectedCategory.value = cat.name
                                viewModel.selectedFilter.value = "STATIC"
                            } else {
                                viewModel.selectedCategory.value = cat.name
                                if (selectedFilter == "STATIC") {
                                    viewModel.selectedFilter.value = "ALL"
                                }
                            }
                        }
                    )
                }
            }

            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(bottom = 120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TaskyCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 28.dp,
                        contentPadding = PaddingValues(28.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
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
                                    imageVector = if (selectedFilter == "STATIC") Icons.Rounded.PushPin else Icons.Rounded.TaskAlt,
                                    contentDescription = "No matching tasks",
                                    tint = if (selectedFilter == "STATIC") Color(0xFF607D8B) else accentColor,
                                    modifier = Modifier.size(28.dp)
                                )
                            }
                            Text(
                                text = if (selectedFilter == "STATIC") "No static tasks yet" else "No matching tasks",
                                style = MaterialTheme.typography.titleMedium,
                                color = taskyColors.ink
                            )
                            Text(
                                text = if (selectedFilter == "STATIC") {
                                    "Pick the \"Static\" category when creating a task to pin it here forever."
                                } else {
                                    "Try clearing filters or add a new task with +."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.muted
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 148.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (selectedFilter == "STATIC") {
                        itemsIndexed(staticTasks, key = { _, t -> "static_${t.id}" }) { idx, task ->
                            TaskyStaggeredReveal(index = idx) {
                                StaticTaskCard(
                                    task = task,
                                    onClick = { onNavigateToTaskDetails(task.id) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        longPressedTask = task
                                    }
                                )
                            }
                        }
                    } else {
                        itemsIndexed(regularTasks, key = { _, t -> "task_${t.id}" }) { idx, task ->
                            TaskyStaggeredReveal(index = idx) {
                                TaskDashboardItem(
                                    task = task,
                                    accentColor = accentColor,
                                    timeFormat24h = timeFormat24h,
                                    onCheckedChange = { viewModel.toggleTaskCompletion(task) },
                                    onClick = { onNavigateToTaskDetails(task.id) },
                                    onLongClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        longPressedTask = task
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        TaskyFloatingBottomDock(
            currentTab = TaskyTab.TASKS,
            onNavigateToHome = onNavigateToHome,
            onNavigateToCalendar = onNavigateToCalendar,
            onNavigateToTasks = {},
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

    longPressedTask?.let { selectedTask ->
        TaskQuickActionsDialog(
            task = selectedTask,
            onDismiss = { longPressedTask = null },
            onEdit = {
                longPressedTask = null
                onNavigateToEditTask(selectedTask.id)
            },
            onDeleteConfirmed = {
                TaskAlarmScheduler(context).cancelAlarm(selectedTask)
                viewModel.deleteTask(selectedTask)
                longPressedTask = null
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StaticTaskCard(
    task: Task,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val taskyColors = LocalTaskyColors.current
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(taskyColors.card, shape)
            .border(1.dp, Color(0xFF607D8B).copy(alpha = if (taskyColors.isDark) 0.35f else 0.22f), shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .testTag("static_task_card_${task.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CategoryPastelIcon(
            categoryName = "Static",
            size = 42.dp,
            cornerRadius = 14.dp,
            backgroundColor = if (taskyColors.isDark) Color(0xFF607D8B).copy(alpha = 0.25f) else PastelStatic
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = taskyColors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val subtitle = if (task.description.isNotBlank()) {
                task.description
            } else {
                "Static"
            }
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                ),
                color = taskyColors.muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun TaskQuickActionsDialog(
    task: Task,
    onDismiss: () -> Unit,
    onEdit: () -> Unit,
    onDeleteConfirmed: () -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    val accentColor = MaterialTheme.colorScheme.primary
    var confirmingDelete by remember(task.id) { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = taskyColors.card,
            border = BorderStroke(1.dp, if (confirmingDelete) taskyColors.danger.copy(alpha = 0.6f) else taskyColors.divider),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("task_quick_actions_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CategoryPastelIcon(
                        categoryName = task.categoryName.ifBlank { "Task" },
                        size = 42.dp,
                        cornerRadius = 14.dp
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (confirmingDelete) "Delete task?" else task.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = taskyColors.ink,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (confirmingDelete) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (task.isStatic) {
                                    "This removes \"${task.title}\" permanently."
                                } else {
                                    "This removes \"${task.title}\" and cancels its reminder."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.muted
                            )
                        }
                    }
                }

                if (!confirmingDelete) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            onClick = onEdit,
                            shape = RoundedCornerShape(22.dp),
                            color = taskyColors.primaryTint,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 68.dp)
                                .testTag("quick_action_edit_button")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Edit task", tint = accentColor)
                                Text("Edit", style = MaterialTheme.typography.labelLarge, color = taskyColors.ink)
                            }
                        }

                        Surface(
                            onClick = { confirmingDelete = true },
                            shape = RoundedCornerShape(22.dp),
                            color = taskyColors.dangerBg,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 68.dp)
                                .testTag("quick_action_delete_button")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete task", tint = taskyColors.dangerText)
                                Text("Delete", style = MaterialTheme.typography.labelLarge, color = taskyColors.dangerText)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (confirmingDelete) {
                        TextButton(onClick = { confirmingDelete = false }) {
                            Text("Back", color = taskyColors.muted)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TaskyDangerButton(
                            text = "Delete",
                            onClick = onDeleteConfirmed,
                            modifier = Modifier.testTag("confirm_delete_task_button")
                        )
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = taskyColors.muted)
                        }
                    }
                }
            }
        }
    }
}
