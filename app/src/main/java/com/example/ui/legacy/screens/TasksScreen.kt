package com.example.ui.legacy.screens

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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TaskAlt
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.model.Task
import com.example.receiver.TaskAlarmScheduler
import com.example.ui.TaskViewModel
import com.example.ui.legacy.components.CategoryIcon
import com.example.ui.legacy.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    viewModel: TaskViewModel,
    onNavigateToHome: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSettings: () -> Unit,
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
    val accentColor = MaterialTheme.colorScheme.primary
    val taskyColors = LocalTaskyColors.current

    val searchQuery by viewModel.searchQuery.collectAsState()
    val selectedFilter by viewModel.selectedFilter.collectAsState()
    val selectedCategory by viewModel.selectedCategory.collectAsState()

    var longPressedTask by remember { mutableStateOf<Task?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            TaskyBottomBar(
                currentTab = TaskyTab.TASKS,
                onNavigateToHome = onNavigateToHome,
                onNavigateToCalendar = onNavigateToCalendar,
                onNavigateToTasks = {}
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
                    eyebrow = "Task manager",
                    title = "Tasks",
                    trailing = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(onClick = onNavigateToHome) {
                                Icon(
                                    Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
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

            Spacer(modifier = Modifier.height(16.dp))

            // Pill-shaped search bar
            TaskyStaggeredReveal(index = 1) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { viewModel.searchQuery.value = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Search tasks, categories...") },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search", tint = accentColor) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { viewModel.searchQuery.value = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    colors = taskyTextFieldColors(accentColor)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Pill filter chips
            val filters = listOf(
                "ALL" to "All",
                "TODAY" to "Today",
                "WEEK" to "This week",
                "MONTH" to "This month",
                "OVERDUE" to "Overdue",
                "COMPLETED" to "Done"
            )

            TaskyStaggeredReveal(index = 2) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { (key, label) ->
                        val isSelected = selectedFilter == key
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
                                .clickable { viewModel.selectedFilter.value = key }
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) OnGoldDark else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Category pills
            TaskyStaggeredReveal(index = 3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val allCatsSelected = selectedCategory == null
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(
                                color = if (allCatsSelected) accentColor else taskyColors.cardSubtle,
                                shape = CircleShape
                            )
                            .border(
                                width = 1.dp,
                                color = if (allCatsSelected) accentColor else taskyColors.hairlineSoft,
                                shape = CircleShape
                            )
                            .clickable { viewModel.selectedCategory.value = null }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "All categories",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (allCatsSelected) OnGoldDark else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    categories.forEach { cat ->
                        val isSelected = selectedCategory == cat.name

                        Row(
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
                                .clickable { viewModel.selectedCategory.value = cat.name }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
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
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) OnGoldDark else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Tasks List or Empty State
            if (tasks.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    TaskyCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(32.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            TaskyIconBadge(
                                icon = Icons.Filled.TaskAlt,
                                tint = accentColor,
                                contentDescription = "Empty",
                                size = 56.dp
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "Nothing here yet. Add a new task?",
                                style = MaterialTheme.typography.bodyMedium,
                                color = taskyColors.textSecondary,
                                textAlign = TextAlign.Center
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
                    itemsIndexed(tasks, key = { _, t -> t.id }) { idx, task ->
                        TaskyStaggeredReveal(index = idx) {
                            TaskDashboardItem(
                                task = task,
                                accentColor = accentColor,
                                onCheckedChange = { viewModel.toggleTaskCompletion(task) },
                                onClick = { onNavigateToTaskDetails(task.id) },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    longPressedTask = task
                                },
                                onPostponeClick = { viewModel.postponeTask(task) },
                                onIgnoreClick = { viewModel.ignoreTask(task) }
                            )
                        }
                    }
                }
            }
        }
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

    val containerColor = if (taskyColors.isDark) taskyColors.cardElevated else MaterialTheme.colorScheme.surface
    val actionCardBg = if (taskyColors.isDark) taskyColors.cardSubtle else LightCardSubtle
    val outerBorderColor = when {
        confirmingDelete -> DangerCrimson.copy(alpha = 0.85f)
        taskyColors.isDark -> accentColor.copy(alpha = 0.75f)
        else -> MaterialTheme.colorScheme.outline
    }
    val editBorderColor = if (taskyColors.isDark) {
        accentColor.copy(alpha = 0.65f)
    } else {
        MaterialTheme.colorScheme.outline
    }
    val deleteBorderColor = DangerCrimson.copy(alpha = 0.65f)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = containerColor,
            border = BorderStroke(1.5.dp, outerBorderColor),
            tonalElevation = 0.dp,
            shadowElevation = 12.dp,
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
                    CategoryIcon(
                        categoryName = task.categoryName.ifBlank { null },
                        size = 36.dp,
                        animated = false
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (confirmingDelete) "Delete task?" else task.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (confirmingDelete) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "This removes \"${task.title}\" and cancels its reminder.",
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.textSecondary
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
                            shape = RoundedCornerShape(20.dp),
                            color = actionCardBg,
                            border = BorderStroke(1.dp, editBorderColor),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 64.dp)
                                .testTag("quick_action_edit_button")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit task",
                                    tint = accentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Edit",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            onClick = { confirmingDelete = true },
                            shape = RoundedCornerShape(20.dp),
                            color = actionCardBg,
                            border = BorderStroke(1.dp, deleteBorderColor),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 64.dp)
                                .testTag("quick_action_delete_button")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 14.dp, horizontal = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete task",
                                    tint = DangerCrimson,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Delete",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = DangerCrimson
                                )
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
                            Text("Back", color = taskyColors.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onDeleteConfirmed,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = DangerCrimson,
                                contentColor = WarmWhite
                            ),
                            shape = CircleShape,
                            modifier = Modifier.testTag("confirm_delete_task_button")
                        ) {
                            Text("Delete")
                        }
                    } else {
                        TextButton(onClick = onDismiss) {
                            Text("Cancel", color = taskyColors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}
