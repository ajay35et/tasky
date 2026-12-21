package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Loop
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ChecklistItem
import com.example.ui.TaskViewModel
import com.example.ui.theme.*
import com.example.util.RecurrenceUtils
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun TaskDetailsScreen(
    viewModel: TaskViewModel,
    taskId: Int,
    onNavigateBack: () -> Unit,
    onNavigateToEditTask: (Int) -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    val accentColor = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val timeFormat24h by viewModel.timeFormat24h.collectAsState()

    val taskFlow = remember(taskId) { viewModel.getTaskByIdFlow(taskId) }
    val task by taskFlow.collectAsState(initial = null)

    val moshi = remember { Moshi.Builder().add(KotlinJsonAdapterFactory()).build() }
    val checklistAdapter = remember {
        val type = Types.newParameterizedType(List::class.java, ChecklistItem::class.java)
        moshi.adapter<List<ChecklistItem>>(type)
    }

    val checklistItems = remember(task?.checklistJson) {
        try {
            task?.let { checklistAdapter.fromJson(it.checklistJson) } ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    val shortDateFormat = remember { SimpleDateFormat("EEE, MMM d", Locale.getDefault()) }
    val timePattern = if (timeFormat24h) "HH:mm" else "h:mm a"
    val timeFormat = remember(timePattern) { SimpleDateFormat(timePattern, Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (taskyColors.isDark) 0.55f else 0.16f))
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Light dimmed header strip
            Spacer(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(28.dp)
                    .clickable(onClick = onNavigateBack)
            )

            // Bottom-sheet style full white/card sheet with 36dp top corners
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                shape = RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp),
                color = taskyColors.card,
                shadowElevation = 16.dp
            ) {
                val t = task
                if (t == null) {
                    val brush = taskyShimmerBrush()
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .width(42.dp)
                                .height(4.dp)
                                .background(taskyColors.outline, CircleShape)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.7f)
                                .height(32.dp)
                                .align(Alignment.CenterHorizontally)
                                .background(brush, RoundedCornerShape(10.dp))
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(100.dp)
                                .background(brush, RoundedCornerShape(22.dp))
                        )
                    }
                } else {
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Drag handle + close / edit row
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(44.dp)
                                    .height(4.5.dp)
                                    .background(taskyColors.outline.copy(alpha = 0.7f), CircleShape)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TaskyIconCircleButton(
                                    icon = Icons.Rounded.Close,
                                    contentDescription = "Close",
                                    containerColor = taskyColors.cardSubtle,
                                    onClick = onNavigateBack
                                )
                                TaskyIconCircleButton(
                                    icon = Icons.Rounded.Edit,
                                    contentDescription = "Edit task",
                                    containerColor = taskyColors.cardSubtle,
                                    onClick = { onNavigateToEditTask(taskId) }
                                )
                            }
                        }

                        // Scrollable content
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Black pill with time range (hidden for static tasks)
                            if (!t.isStatic) {
                                val rangePillText = if (t.hasTime) {
                                    "${timeFormat.format(Date(t.startTime))} – ${timeFormat.format(Date(t.endTime))}"
                                } else {
                                    "All day"
                                }
                                Surface(
                                    shape = CircleShape,
                                    color = if (taskyColors.isDark) taskyColors.ink else TaskyInkLight
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = if (taskyColors.isDark) TaskyInkLight else Color.White,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = rangePillText,
                                            style = MaterialTheme.typography.labelSmall.tnum(FontWeight.Bold),
                                            color = if (taskyColors.isDark) TaskyInkLight else Color.White
                                        )
                                    }
                                }
                            }

                            // Centered title (26sp, 800) with optional red repeat icon
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = t.title,
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontSize = 26.sp,
                                        lineHeight = 32.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = taskyColors.ink,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (!t.isStatic && RecurrenceUtils.isRepeating(t)) {
                                    RepeatIconBadge(
                                        repeatRule = t.repeatRule,
                                        repeatInterval = t.repeatInterval,
                                        iconSize = 20.dp
                                    )
                                }
                            }

                            // Description (full text for static tasks; max 2 lines for regular tasks)
                            if (t.description.isNotBlank()) {
                                Text(
                                    text = t.description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = taskyColors.muted,
                                    textAlign = TextAlign.Center,
                                    maxLines = if (t.isStatic) Int.MAX_VALUE else 2,
                                    overflow = if (t.isStatic) TextOverflow.Clip else TextOverflow.Ellipsis
                                )
                            }

                            if (t.isStatic) {
                                // Static task chips: Static category (pin) + Created date only
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TaskyChip(
                                        label = "Static",
                                        containerColor = if (taskyColors.isDark) Color(0xFF607D8B).copy(alpha = 0.25f) else PastelStatic,
                                        contentColor = if (taskyColors.isDark) Color(0xFFCFD8DC) else Color(0xFF37474F),
                                        leadingIcon = Icons.Rounded.PushPin
                                    )
                                    TaskyChip(
                                        label = "Created ${shortDateFormat.format(Date(t.createdDate))}",
                                        containerColor = taskyColors.cardSubtle,
                                        contentColor = taskyColors.muted
                                    )
                                }
                            } else {
                                // Chips row: Category (pastel blue), Priority, Date
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TaskyChip(
                                        label = t.categoryName.ifBlank { "Task" },
                                        containerColor = pastelColorForCategory(t.categoryName.ifBlank { "Task" }),
                                        contentColor = PastelInk
                                    )
                                    val isHighPriority = t.priority.equals("HIGH", ignoreCase = true) ||
                                        t.priority.equals("CRITICAL", ignoreCase = true)
                                    TaskyChip(
                                        label = t.priority.lowercase().replaceFirstChar { it.uppercase() },
                                        containerColor = if (isHighPriority) taskyColors.dangerBg else taskyColors.cardSubtle,
                                        contentColor = if (isHighPriority) taskyColors.dangerText else taskyColors.ink
                                    )
                                    TaskyChip(
                                        label = shortDateFormat.format(Date(t.dueDate)),
                                        containerColor = taskyColors.cardSubtle,
                                        contentColor = taskyColors.muted
                                    )
                                }

                                // Two info cards side by side (cardSubtle)
                                val reminderLabel = when {
                                    t.reminderOffsetMinutes < 0 -> "Alerts off"
                                    t.reminderOffsetMinutes == 0 -> "At event time"
                                    else -> "${t.reminderOffsetMinutes} min before"
                                }
                                val repeatLabel = if (RecurrenceUtils.isRepeating(t)) {
                                    RecurrenceUtils.repeatLabel(t.repeatRule, t.repeatInterval)
                                } else {
                                    "Does not repeat"
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(22.dp),
                                        color = taskyColors.cardSubtle
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.NotificationsActive,
                                                contentDescription = "Reminder alert",
                                                tint = accentColor,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Text(
                                                text = "Reminder alert",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = taskyColors.muted
                                            )
                                            Text(
                                                text = reminderLabel,
                                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                                color = taskyColors.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(22.dp),
                                        color = taskyColors.cardSubtle
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (RecurrenceUtils.isRepeating(t)) {
                                                RepeatIconBadge(
                                                    repeatRule = t.repeatRule,
                                                    repeatInterval = t.repeatInterval,
                                                    iconSize = 18.dp
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.Loop,
                                                    contentDescription = "Repeat rule",
                                                    tint = accentColor,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Text(
                                                text = "Repeat rule",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = taskyColors.muted
                                            )
                                            Text(
                                                text = repeatLabel,
                                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                                                color = taskyColors.ink,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }

                            // Subtasks section with pastel cycling cards (accent, yellow, pink)
                            if (checklistItems.isNotEmpty()) {
                                val doneCount = checklistItems.count { it.isChecked }
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Subtasks",
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                            color = taskyColors.ink
                                        )
                                        Text(
                                            text = "$doneCount of ${checklistItems.size} done",
                                            style = MaterialTheme.typography.labelSmall.tnum(FontWeight.Bold),
                                            color = taskyColors.muted
                                        )
                                    }

                                    val cycleColors = listOf(accentColor, PastelYellow, PastelPink)
                                    checklistItems.forEachIndexed { idx, item ->
                                        val bg = cycleColors[idx % cycleColors.size]
                                        val isAccentCard = idx % cycleColors.size == 0
                                        val fg = if (isAccentCard) onAccent else PastelInk
                                        val subFg = fg.copy(alpha = 0.72f)

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 64.dp)
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(bg, RoundedCornerShape(22.dp))
                                                .clickable {
                                                    val updated = checklistItems.map { old ->
                                                        if (old.id == item.id) old.copy(isChecked = !old.isChecked) else old
                                                    }
                                                    viewModel.updateTask(t.copy(checklistJson = checklistAdapter.toJson(updated)))
                                                }
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .background(
                                                        if (item.isChecked) fg else Color.Transparent,
                                                        CircleShape
                                                    )
                                                    .border(1.8.dp, fg, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                if (item.isChecked) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "Done",
                                                        tint = bg,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.text,
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        textDecoration = if (item.isChecked) TextDecoration.LineThrough else null
                                                    ),
                                                    color = fg,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = if (item.isChecked) "Done" else "Pending",
                                                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                                                    color = subFg
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (t.notes.isNotBlank()) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(22.dp),
                                    color = taskyColors.cardSubtle
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Notes",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            color = accentColor
                                        )
                                        Text(
                                            text = t.notes,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = taskyColors.inkSecondary
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                        }

                        if (t.isStatic) {
                            // Static task: no action buttons — non-clickable theme red "Completed" message bar
                            HorizontalDivider(color = taskyColors.divider)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(taskyColors.dangerBg)
                                    .navigationBarsPadding()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Completed",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = taskyColors.dangerText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            // Pinned bottom action row: Done / Tomorrow / Skip
                            HorizontalDivider(color = taskyColors.divider)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                TaskyPrimaryButton(
                                    text = if (t.isCompleted) "Reopen" else "Done",
                                    onClick = { viewModel.toggleTaskCompletion(t) },
                                    modifier = Modifier.weight(1f)
                                )
                                TaskyOutlineButton(
                                    text = "Tomorrow",
                                    onClick = {
                                        viewModel.postponeTask(t)
                                        onNavigateBack()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                TaskyOutlineButton(
                                    text = "Skip",
                                    onClick = {
                                        viewModel.ignoreTask(t)
                                        onNavigateBack()
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
