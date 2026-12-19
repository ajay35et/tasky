package com.example.ui.legacy.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.data.model.ChecklistItem
import com.example.ui.TaskViewModel
import com.example.ui.legacy.components.CategoryIcon
import com.example.ui.legacy.theme.*
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskDetailsScreen(
    viewModel: TaskViewModel,
    taskId: Int,
    onNavigateBack: () -> Unit,
    onNavigateToEditTask: (Int) -> Unit
) {
    val context = LocalContext.current
    val accentColor = MaterialTheme.colorScheme.primary
    val taskyColors = LocalTaskyColors.current

    val taskFlow = remember(taskId) { viewModel.getTaskByIdFlow(taskId) }
    val task by taskFlow.collectAsState(initial = null)

    var showDeleteDialog by remember { mutableStateOf(false) }

    val moshi = remember { Moshi.Builder().add(KotlinJsonAdapterFactory()).build() }
    val checklistAdapter = remember {
        val type = Types.newParameterizedType(List::class.java, ChecklistItem::class.java)
        moshi.adapter<List<ChecklistItem>>(type)
    }

    val checklistItems = remember(task) {
        try {
            task?.let { checklistAdapter.fromJson(it.checklistJson) } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    val dateFormat = remember { SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()) }
    val shortDateFormat = remember { SimpleDateFormat("MMM d", Locale.getDefault()) }
    val timeFormat = remember { SimpleDateFormat("h:mm a", Locale.getDefault()) }
    val timestampFormat = remember { SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        if (task == null) {
            val brush = taskyShimmerBrush()
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .statusBarsPadding()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(16.dp)
                        .background(brush, shape = RoundedCornerShape(8.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(34.dp)
                        .background(brush, shape = RoundedCornerShape(10.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .background(brush, shape = RoundedCornerShape(24.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .background(brush, shape = RoundedCornerShape(24.dp))
                )
            }
        } else {
            val t = task!!
            val priorityColor = when (t.priority) {
                "CRITICAL" -> DangerCrimson
                "HIGH" -> BrandAmber
                "MEDIUM" -> taskyColors.winGreen
                else -> InfoBlue
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding())
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header with CategoryIcon, gold eyebrow (category) and big title
                TaskyStaggeredReveal(index = 0) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CategoryIcon(
                            categoryName = t.categoryName,
                            size = 44.dp,
                            animated = false
                        )
                        TaskyScreenHeader(
                            eyebrow = t.categoryName.ifBlank { "Task" },
                            title = t.title,
                            modifier = Modifier.weight(1f),
                            trailing = {
                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    IconButton(onClick = onNavigateBack) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                    IconButton(onClick = {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, t.title)
                                            putExtra(
                                                Intent.EXTRA_TEXT,
                                                "${t.title}\n${t.description}\nCategory: ${t.categoryName.ifBlank { "None" }}\nPriority: ${t.priority}"
                                            )
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share task"))
                                    }) {
                                        Icon(
                                            Icons.Filled.Share,
                                            contentDescription = "Share",
                                            tint = MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                    IconButton(onClick = { onNavigateToEditTask(taskId) }) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = "Edit",
                                            tint = accentColor
                                        )
                                    }
                                    IconButton(onClick = { showDeleteDialog = true }) {
                                        Icon(
                                            Icons.Filled.Delete,
                                            contentDescription = "Delete",
                                            tint = DangerCrimson
                                        )
                                    }
                                }
                            }
                        )
                    }
                }

                // Priority + Due-date Status Pills
                TaskyStaggeredReveal(index = 1) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaskyStatusPill(
                            text = "${t.priority.lowercase().replaceFirstChar { it.uppercase() }} priority",
                            color = priorityColor,
                            showPulseDot = !t.isCompleted && (t.priority == "CRITICAL" || t.priority == "HIGH")
                        )

                        TaskyStatusPill(
                            text = shortDateFormat.format(t.dueDate),
                            color = accentColor
                        )

                        if (t.isCompleted) {
                            TaskyStatusPill(
                                text = "Done",
                                color = taskyColors.winGreen
                            )
                        }
                    }
                }

                if (t.description.isNotEmpty()) {
                    TaskyStaggeredReveal(index = 2) {
                        TaskyCard {
                            Text(
                                text = t.description,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Schedule & Reminder Card
                TaskyStaggeredReveal(index = 3) {
                    TaskyCard {
                        TaskySectionHeader(title = "Schedule & alert")
                        Spacer(modifier = Modifier.height(14.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TaskyIconBadge(
                                icon = Icons.Filled.CalendarToday,
                                tint = accentColor,
                                contentDescription = "Date"
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Scheduled date",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                                Text(
                                    dateFormat.format(t.dueDate),
                                    style = MaterialTheme.typography.titleMedium.tnum()
                                )
                            }
                        }

                        if (t.hasTime) {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = taskyColors.hairlineSoft)
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TaskyIconBadge(
                                    icon = Icons.Filled.AccessTime,
                                    tint = accentColor,
                                    contentDescription = "Time"
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        "Time window",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = taskyColors.textSecondary
                                    )
                                    Text(
                                        "${timeFormat.format(t.startTime)} – ${timeFormat.format(t.endTime)}",
                                        style = MaterialTheme.typography.titleMedium.tnum()
                                    )
                                }
                            }
                        }

                        if (t.repeatRule != "NONE") {
                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = taskyColors.hairlineSoft)
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TaskyIconBadge(
                                    icon = Icons.Filled.Loop,
                                    tint = accentColor,
                                    contentDescription = "Repeat"
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        "Repeat rule",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = taskyColors.textSecondary
                                    )
                                    Text(
                                        "Repeats ${t.repeatRule.lowercase()} (every ${t.repeatInterval}x)",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        HorizontalDivider(color = taskyColors.hairlineSoft)
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TaskyIconBadge(
                                icon = if (t.reminderOffsetMinutes >= 0) Icons.Filled.NotificationsActive else Icons.Filled.NotificationsOff,
                                tint = accentColor,
                                contentDescription = "Reminder"
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Reminder alert",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                                val text = when {
                                    t.reminderOffsetMinutes < 0 -> "Notifications off"
                                    t.reminderOffsetMinutes == 0 -> "At event time"
                                    else -> "${t.reminderOffsetMinutes} min before"
                                }
                                Text(text, style = MaterialTheme.typography.titleMedium.tnum())
                            }
                        }
                    }
                }

                // Subtasks Checklist
                if (checklistItems.isNotEmpty()) {
                    TaskyStaggeredReveal(index = 4) {
                        TaskyCard {
                            TaskySectionHeader(title = "Subtasks")
                            Spacer(modifier = Modifier.height(8.dp))
                            checklistItems.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = item.isChecked,
                                        onCheckedChange = { checked ->
                                            val updatedList = checklistItems.map { old ->
                                                if (old.id == item.id) old.copy(isChecked = checked) else old
                                            }
                                            val updatedJson = checklistAdapter.toJson(updatedList)
                                            viewModel.updateTask(t.copy(checklistJson = updatedJson))
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = accentColor,
                                            checkmarkColor = OnGoldDark,
                                            uncheckedColor = taskyColors.hairlineStrong
                                        )
                                    )
                                    Text(
                                        text = item.text,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDecoration = if (item.isChecked) TextDecoration.LineThrough else null
                                        ),
                                        color = if (item.isChecked) taskyColors.textSecondary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Notes
                if (t.notes.isNotEmpty()) {
                    TaskyStaggeredReveal(index = 5) {
                        TaskyCard {
                            TaskySectionHeader(title = "Notes")
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = t.notes,
                                style = MaterialTheme.typography.bodyMedium,
                                color = taskyColors.textSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Text(
                    text = "Created ${timestampFormat.format(t.createdDate)} · Updated ${timestampFormat.format(t.updatedDate)}",
                    style = MaterialTheme.typography.bodySmall.tnum(FontWeight.Normal),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (t.isCompleted) {
                        TaskyOutlinedButton(
                            text = "Reopen",
                            onClick = { viewModel.toggleTaskCompletion(t) },
                            icon = Icons.Filled.Undo,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        TaskyPrimaryButton(
                            text = "Done",
                            onClick = { viewModel.toggleTaskCompletion(t) },
                            icon = Icons.Filled.Check,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    TaskyOutlinedButton(
                        text = "Duplicate",
                        onClick = {
                            viewModel.duplicateTask(t)
                            onNavigateBack()
                        },
                        icon = Icons.Filled.ContentCopy,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (showDeleteDialog) {
            AlertDialog(
                onDismissRequest = { showDeleteDialog = false },
                containerColor = taskyColors.cardElevated,
                shape = RoundedCornerShape(28.dp),
                title = { Text("Delete task", style = MaterialTheme.typography.titleLarge) },
                text = {
                    Text(
                        "Are you sure you want to permanently delete this task? This action cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = taskyColors.textSecondary
                    )
                },
                confirmButton = {
                    TaskyDangerButton(
                        text = "Delete",
                        onClick = {
                            task?.let { viewModel.deleteTask(it) }
                            showDeleteDialog = false
                            onNavigateBack()
                        }
                    )
                },
                dismissButton = {
                    TaskyOutlinedButton(
                        text = "Cancel",
                        onClick = { showDeleteDialog = false }
                    )
                }
            )
        }
    }
}
