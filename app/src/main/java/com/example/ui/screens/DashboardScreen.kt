package com.example.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.Task
import com.example.receiver.TaskAlarmScheduler
import com.example.ui.NextReminderInfo
import com.example.ui.TaskViewModel
import com.example.ui.components.checkReminderHealth
import com.example.ui.components.openBatteryOptimizationSettings
import com.example.ui.components.openExactAlarmSettings
import com.example.ui.components.openFullScreenIntentSettings
import com.example.ui.components.openNotificationSettings
import com.example.ui.components.openOverlaySettings
import com.example.data.recurrence.RecurrenceHelper
import com.example.ui.theme.*
import com.example.util.RecurrenceUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: TaskViewModel,
    onNavigateToTasks: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToCreateTask: () -> Unit,
    onNavigateToTaskDetails: (Int) -> Unit,
    onNavigateToEditTask: (Int) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val tasks by viewModel.tasks.collectAsState()
    val history by viewModel.history.collectAsState()
    val nextInfo by viewModel.nextReminderInfo.collectAsState()
    val username by viewModel.username.collectAsState()
    val timeFormat24h by viewModel.timeFormat24h.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val availableUpdateIsBeta by viewModel.availableUpdateIsBeta.collectAsState()
    val notificationsMuted by viewModel.notificationsMuted.collectAsState()
    val appActive by viewModel.appActive.collectAsState()
    val taskyColors = LocalTaskyColors.current
    val accentColor = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val animationsEnabled = rememberAnimationsEnabled()
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    var longPressedTask by remember { mutableStateOf<Task?>(null) }
    var actionSheetTask by remember { mutableStateOf<Task?>(null) }
    var showReminderHealthSheet by remember { mutableStateOf(false) }
    var showShutDownDialog by remember { mutableStateOf(false) }
    var showActivateDialog by remember { mutableStateOf(false) }

    var health by remember { mutableStateOf(checkReminderHealth(context)) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                health = checkReminderHealth(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var nowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(nextInfo?.triggerTimeMillis) {
        while (true) {
            nowMillis = System.currentTimeMillis()
            val remaining = (nextInfo?.triggerTimeMillis ?: 0L) - nowMillis
            val step = if (remaining in 1L..120_000L) 1_000L else 15_000L
            delay(step)
        }
    }

    val initials = remember(username) {
        val clean = username.trim()
        if (clean.isEmpty()) "TY"
        else {
            val words = clean.split(" ").filter { it.isNotBlank() }
            if (words.size > 1) {
                "${words[0].take(1)}${words[1].take(1)}".uppercase()
            } else {
                clean.take(2).uppercase()
            }
        }
    }

    val greetingLabel = remember {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning"
            in 12..16 -> "Good afternoon"
            in 17..21 -> "Good evening"
            else -> "Late night"
        }
    }

    val todayStart = remember(nowMillis / 60_000L) {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val todayEnd = remember(todayStart) {
        Calendar.getInstance().apply {
            timeInMillis = todayStart
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    val todayTasks = remember(tasks, todayStart) {
        val todayCal = Calendar.getInstance().apply { timeInMillis = todayStart }
        tasks.filter {
            !it.isStatic && !it.isArchived && RecurrenceHelper.isStoredOnDay(it, todayCal)
        }.sortedWith(compareBy<Task> { it.isCompleted }.thenBy { if (it.hasTime) it.startTime else it.dueDate })
    }

    val completedRepeatingToday = remember(tasks, history, todayStart, todayEnd) {
        val repeatingTaskIds = tasks.filter { RecurrenceHelper.isRepeating(it) }.map { it.id }.toSet()
        history
            .filter {
                it.actionTaken == "COMPLETED" &&
                    it.triggeredTime in todayStart..todayEnd &&
                    it.taskId in repeatingTaskIds
            }
            .map { it.taskId }
            .toSet()
            .size
    }

    val completedOneTimeToday = remember(todayTasks) {
        todayTasks.count { !RecurrenceHelper.isRepeating(it) && it.isCompleted }
    }
    val completedToday = completedOneTimeToday + completedRepeatingToday
    val pendingToday = remember(todayTasks) { todayTasks.count { !it.isCompleted } }
    val goalTotal = completedToday + pendingToday

    val overdueTasks = remember(tasks, nowMillis, todayStart) {
        tasks.filter {
            !it.isStatic && !it.isCompleted && !it.isArchived && !RecurrenceHelper.isRepeating(it) && (
                (it.hasTime && it.startTime < nowMillis) ||
                    (!it.hasTime && it.dueDate < todayStart)
                )
        }.sortedBy { if (it.hasTime) it.startTime else it.dueDate }
    }

    val rawProgress = if (goalTotal == 0) 0f else completedToday.toFloat() / goalTotal.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = if (animationsEnabled) 450 else 0, easing = EaseInOutSine),
        label = "daily_goal_progress"
    )

    val timePattern = if (timeFormat24h) "HH:mm" else "h:mm a"
    val timeFormatter = remember(timePattern) { SimpleDateFormat(timePattern, Locale.getDefault()) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(taskyColors.screenBg)
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = 148.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Top bar: avatar + greeting + bell button
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(onClick = onNavigateToSettings)
                            .padding(end = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(PastelYellow, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = initials,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp
                                ),
                                color = PastelInk
                            )
                        }
                        Column {
                            Text(
                                text = greetingLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.muted,
                                maxLines = 1
                            )
                            Text(
                                text = username.ifBlank { "Tasky User" },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = taskyColors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    MuteBellButton(
                        isActive = appActive,
                        isMuted = notificationsMuted,
                        showOverdueDot = appActive && !notificationsMuted && overdueTasks.isNotEmpty(),
                        animationsEnabled = animationsEnabled,
                        onToggle = {
                            if (!appActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showActivateDialog = true
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val nowMuted = viewModel.toggleMute()
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    if (nowMuted) {
                                        val result = snackbarHostState.showSnackbar(
                                            message = "Reminders muted - no notifications or pop-ups",
                                            actionLabel = "Unmute",
                                            duration = SnackbarDuration.Short
                                        )
                                        if (result == SnackbarResult.ActionPerformed && viewModel.notificationsMuted.value) {
                                            viewModel.toggleMute()
                                            snackbarHostState.showSnackbar(
                                                message = "Reminders are back on",
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    } else {
                                        snackbarHostState.showSnackbar(
                                            message = "Reminders are back on",
                                            duration = SnackbarDuration.Short
                                        )
                                    }
                                }
                            }
                        },
                        onLongClick = {
                            if (appActive) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showShutDownDialog = true
                            }
                        }
                    )
                }

                // Inactive status chip under greeting row
                AnimatedVisibility(
                    visible = !appActive,
                    enter = expandVertically(tween(if (animationsEnabled) 220 else 0)) +
                        fadeIn(tween(if (animationsEnabled) 220 else 0)),
                    exit = shrinkVertically(tween(if (animationsEnabled) 180 else 0)) +
                        fadeOut(tween(if (animationsEnabled) 160 else 0))
                ) {
                    val chipBg = if (taskyColors.isDark) Color(0xFF2B2938) else Color(0xFFE7E5F0)
                    val chipContent = if (taskyColors.isDark) Color(0xFFD2CFE0) else Color(0xFF4A475C)
                    Row(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(chipBg, CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                showActivateDialog = true
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("inactive_banner_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PowerSettingsNew,
                            contentDescription = null,
                            tint = chipContent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tasky is inactive - tap to activate",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = chipContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Muted status chip under greeting row (only when app is active)
                AnimatedVisibility(
                    visible = appActive && notificationsMuted,
                    enter = expandVertically(tween(if (animationsEnabled) 220 else 0)) +
                        fadeIn(tween(if (animationsEnabled) 220 else 0)),
                    exit = shrinkVertically(tween(if (animationsEnabled) 180 else 0)) +
                        fadeOut(tween(if (animationsEnabled) 160 else 0))
                ) {
                    val chipBg = if (taskyColors.isDark) Color(0xFF3A1A22) else Color(0xFFFFE4E8)
                    val chipContent = if (taskyColors.isDark) Color(0xFFFF8F99) else Color(0xFF9E1C2B)
                    Row(
                        modifier = Modifier
                            .padding(top = 12.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(chipBg, CircleShape)
                            .clickable {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                if (viewModel.notificationsMuted.value) {
                                    viewModel.toggleMute()
                                    coroutineScope.launch {
                                        snackbarHostState.currentSnackbarData?.dismiss()
                                        snackbarHostState.showSnackbar(
                                            message = "Reminders are back on",
                                            duration = SnackbarDuration.Short
                                        )
                                    }
                                }
                            }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                            .testTag("muted_banner_chip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsOff,
                            contentDescription = null,
                            tint = chipContent,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Reminders muted - tap bell to turn on",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = chipContent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Headline: "You have N" / "tasks for today"
            item {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "You have $pendingToday",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.Medium,
                            fontSize = 34.sp,
                            lineHeight = 38.sp
                        ),
                        color = taskyColors.inkSecondary
                    )
                    Text(
                        text = if (pendingToday == 1) "task for today" else "tasks for today",
                        style = MaterialTheme.typography.displayMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 34.sp,
                            lineHeight = 38.sp
                        ),
                        color = taskyColors.ink
                    )

                    if (overdueTasks.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        TaskyChip(
                            label = "${overdueTasks.size} overdue · finish it now",
                            containerColor = taskyColors.dangerBg,
                            contentColor = taskyColors.dangerText,
                            showDot = true,
                            dotColor = taskyColors.danger,
                            onClick = { onNavigateToTaskDetails(overdueTasks.first().id) },
                            modifier = Modifier.testTag("overdue_chip")
                        )
                    }
                }
            }

            // Daily goal card (full width)
            item {
                TaskyCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp),
                    cornerRadius = 24.dp,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    onClick = onNavigateToTasks
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(52.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val trackColor = taskyColors.primaryTint
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val stroke = 5.5.dp.toPx()
                                drawArc(
                                    color = trackColor,
                                    startAngle = 0f,
                                    sweepAngle = 360f,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                                drawArc(
                                    color = accentColor,
                                    startAngle = -90f,
                                    sweepAngle = 360f * animatedProgress,
                                    useCenter = false,
                                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                                )
                            }
                            Text(
                                text = "$completedToday/$goalTotal",
                                style = MaterialTheme.typography.labelSmall.tnum(FontWeight.ExtraBold),
                                color = taskyColors.ink,
                                maxLines = 1
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily goal",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = taskyColors.ink,
                                maxLines = 1
                            )
                            Text(
                                text = if (pendingToday == 0 && goalTotal > 0) {
                                    "All done for today!"
                                } else if (goalTotal == 0) {
                                    "No tasks scheduled today"
                                } else {
                                    "$pendingToday left today"
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = taskyColors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Next reminder HERO CARD
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Next reminder",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = taskyColors.ink
                    )
                    NextReminderHeroCard(
                        nextInfo = nextInfo,
                        nowMillis = nowMillis,
                        accentColor = accentColor,
                        onAccent = onAccent,
                        timeFormatter = timeFormatter,
                        onClick = { id -> onNavigateToTaskDetails(id) }
                    )
                }
            }

            // Today's tasks section header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Today's tasks",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = taskyColors.ink
                    )
                    TextButton(
                        onClick = onNavigateToTasks,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Text(
                            text = "See all",
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = if (taskyColors.isDark) accentColor else taskyColors.primaryDark
                        )
                    }
                }
            }

            if (todayTasks.isEmpty()) {
                item {
                    TaskyCard(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = 24.dp,
                        contentPadding = PaddingValues(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(taskyColors.primaryTint, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EventNote,
                                    contentDescription = "No tasks today",
                                    tint = accentColor,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Text(
                                text = "No reminders. Enjoy the calm.",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = taskyColors.muted
                            )
                        }
                    }
                }
            } else {
                itemsIndexed(todayTasks, key = { _, t -> t.id }) { idx, task ->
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

        // Floating dark pill nav bar + "+" FAB + Update button directly above "+"
        TaskyFloatingBottomDock(
            currentTab = TaskyTab.HOME,
            onNavigateToHome = {},
            onNavigateToCalendar = onNavigateToCalendar,
            onNavigateToTasks = onNavigateToTasks,
            onNavigateToSettings = onNavigateToSettings,
            onAddClick = onNavigateToCreateTask,
            modifier = Modifier.align(Alignment.BottomCenter),
            updateButton = {
                val updateRelease = availableUpdate
                AnimatedVisibility(
                    visible = updateRelease != null,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    if (updateRelease != null) {
                        TaskyUpdateFabButton(
                            versionName = updateRelease.latestVersionName,
                            isBeta = availableUpdateIsBeta || updateRelease.isPrerelease,
                            onClick = { viewModel.reopenUpdateDialog() }
                        )
                    }
                }
            }
        )

        // Floating pill Snackbar positioned cleanly above the bottom dock
        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 94.dp)
        ) { data ->
            Surface(
                shape = CircleShape,
                color = if (taskyColors.isDark) taskyColors.cardElevated else Color(0xFF14131F),
                shadowElevation = 10.dp
            ) {
                Row(
                    modifier = Modifier.padding(start = 18.dp, end = if (data.visuals.actionLabel != null) 8.dp else 18.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = data.visuals.message,
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (data.visuals.actionLabel != null) {
                        TextButton(
                            onClick = { data.performAction() },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = data.visuals.actionLabel!!,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color(0xFFFFD566)
                            )
                        }
                    }
                }
            }
        }
    }

    // Quick actions dialog on long-press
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

    // Done / Tomorrow / Skip bottom sheet (preserved for quick reminder actions)
    actionSheetTask?.let { selectedTask ->
        ModalBottomSheet(
            onDismissRequest = { actionSheetTask = null },
            containerColor = taskyColors.card,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = selectedTask.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = taskyColors.ink
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TaskyPrimaryButton(
                        text = "Done",
                        icon = Icons.Rounded.CheckCircle,
                        onClick = {
                            viewModel.toggleTaskCompletion(selectedTask)
                            actionSheetTask = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TaskyOutlineButton(
                        text = "Tomorrow",
                        icon = Icons.Rounded.Today,
                        onClick = {
                            viewModel.postponeTask(selectedTask)
                            actionSheetTask = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                    TaskyOutlineButton(
                        text = "Skip",
                        icon = Icons.Rounded.SkipNext,
                        onClick = {
                            viewModel.ignoreTask(selectedTask)
                            actionSheetTask = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showReminderHealthSheet) {
        ModalBottomSheet(
            onDismissRequest = { showReminderHealthSheet = false },
            containerColor = taskyColors.card,
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = accentColor
                        )
                        Text(
                            text = "Reminder health",
                            style = MaterialTheme.typography.titleLarge,
                            color = taskyColors.ink
                        )
                    }
                    TaskyIconCircleButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = { showReminderHealthSheet = false }
                    )
                }

                Text(
                    text = if (health.allHealthy) {
                        "All permissions are active. Your reminders will fire on time."
                    } else {
                        "Some permissions are missing and could delay reminders."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = taskyColors.muted
                )

                val items = listOf(
                    Triple("Notifications", health.notificationsAllowed) { openNotificationSettings(context) },
                    Triple("Exact alarms", health.exactAlarmsAllowed) { openExactAlarmSettings(context) },
                    Triple("Display over apps", health.overlayAllowed) { openOverlaySettings(context) },
                    Triple("Full-screen alerts", health.fullScreenIntentAllowed) { openFullScreenIntentSettings(context) },
                    Triple("Battery unrestricted", health.batteryOptimizationOff) { openBatteryOptimizationSettings(context) }
                )
                items.forEach { (label, ok, action) ->
                    TaskyChip(
                        label = if (ok) "$label · Active" else "$label · Tap to enable",
                        containerColor = if (ok) taskyColors.winChipBg else taskyColors.dangerBg,
                        contentColor = if (ok) taskyColors.winGreen else taskyColors.dangerText,
                        showDot = true,
                        dotColor = if (ok) taskyColors.winGreen else taskyColors.danger,
                        onClick = if (ok) null else action,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }

    if (showShutDownDialog) {
        ShutDownConfirmDialog(
            onConfirmShutDown = {
                showShutDownDialog = false
                viewModel.shutDownApp()
                Toast.makeText(context, "Tasky is shut down", Toast.LENGTH_SHORT).show()
            },
            onCancel = { showShutDownDialog = false }
        )
    }

    if (showActivateDialog) {
        TaskyInactiveDialog(
            onActivate = {
                showActivateDialog = false
                viewModel.activateApp()
                Toast.makeText(context, "Tasky is active - reminders synced", Toast.LENGTH_SHORT).show()
            },
            onLater = { showActivateDialog = false }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MuteBellButton(
    isActive: Boolean,
    isMuted: Boolean,
    showOverdueDot: Boolean,
    animationsEnabled: Boolean,
    onToggle: () -> Unit,
    onLongClick: () -> Unit
) {
    val startColor by animateColorAsState(
        targetValue = when {
            !isActive -> Color(0xFF7D7B8E)
            isMuted -> Color(0xFFE5484D)
            else -> Color(0xFF7462DB)
        },
        animationSpec = tween(durationMillis = if (animationsEnabled) 250 else 0),
        label = "mute_bell_grad_start"
    )
    val endColor by animateColorAsState(
        targetValue = when {
            !isActive -> Color(0xFF646175)
            isMuted -> Color(0xFFFF8A5B)
            else -> Color(0xFFF27BEF)
        },
        animationSpec = tween(durationMillis = if (animationsEnabled) 250 else 0),
        label = "mute_bell_grad_end"
    )
    val glowColor = when {
        !isActive -> Color(0xFF646175)
        isMuted -> Color(0xFFE5484D)
        else -> Color(0xFF7462DB)
    }

    val bellState = when {
        !isActive -> 0
        isMuted -> 1
        else -> 2
    }

    // Small bounce animation whenever active or mute state changes
    val bounceScale = remember { Animatable(1f) }
    var firstComposition by remember { mutableStateOf(true) }
    LaunchedEffect(bellState) {
        if (firstComposition) {
            firstComposition = false
            return@LaunchedEffect
        }
        if (animationsEnabled) {
            bounceScale.snapTo(0.84f)
            bounceScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                )
            )
        } else {
            bounceScale.snapTo(1f)
        }
    }

    // Gentle ring/shake once when the Home screen opens (only when active and alerts are ON)
    val ringRotation = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (animationsEnabled && isActive && !isMuted) {
            delay(350L)
            val swings = listOf(-12f, 12f, -8f, 8f, -4f, 0f)
            for (angle in swings) {
                ringRotation.animateTo(
                    targetValue = angle,
                    animationSpec = tween(durationMillis = 70, easing = EaseInOutSine)
                )
            }
        }
    }

    val cdText = when {
        !isActive -> "Tasky is inactive, tap to activate"
        isMuted -> "Unmute reminders, long press to shut down Tasky"
        else -> "Mute all reminders, long press to shut down Tasky"
    }
    val stateDesc = when {
        !isActive -> "Inactive"
        isMuted -> "Muted"
        else -> "On"
    }

    Box(
        modifier = Modifier
            .size(48.dp)
            .semantics {
                role = if (isActive) Role.Switch else Role.Button
                stateDescription = stateDesc
                contentDescription = cdText
            }
            .clip(CircleShape)
            .combinedClickable(
                onClick = onToggle,
                onLongClick = onLongClick
            )
            .testTag("mute_bell_button"),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = bounceScale.value
                    scaleY = bounceScale.value
                }
                .shadow(
                    elevation = if (isActive) 10.dp else 4.dp,
                    shape = CircleShape,
                    spotColor = glowColor.copy(alpha = if (isActive) 0.55f else 0.25f),
                    ambientColor = glowColor.copy(alpha = if (isActive) 0.4f else 0.2f)
                )
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(startColor, endColor),
                        start = Offset.Zero,
                        end = Offset(140f, 140f)
                    ),
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = bellState,
                transitionSpec = {
                    (fadeIn(tween(if (animationsEnabled) 200 else 0)) +
                        scaleIn(initialScale = 0.78f, animationSpec = tween(if (animationsEnabled) 200 else 0)))
                        .togetherWith(
                            fadeOut(tween(if (animationsEnabled) 140 else 0)) +
                                scaleOut(targetScale = 0.78f, animationSpec = tween(if (animationsEnabled) 140 else 0))
                        )
                },
                label = "mute_bell_icon_swap"
            ) { state ->
                val icon = when (state) {
                    0 -> Icons.Rounded.PowerSettingsNew
                    1 -> Icons.Rounded.NotificationsOff
                    else -> Icons.Rounded.NotificationsActive
                }
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            rotationZ = if (state == 2) ringRotation.value else 0f
                        }
                )
            }
        }

        if (showOverdueDot && isActive) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 3.dp, end = 3.dp)
                    .size(11.dp)
                    .background(Color(0xFFE5484D), CircleShape)
                    .border(2.dp, Color.White, CircleShape)
            )
        }
    }
}

@Composable
private fun NextReminderHeroCard(
    nextInfo: NextReminderInfo?,
    nowMillis: Long,
    accentColor: Color,
    onAccent: Color,
    timeFormatter: SimpleDateFormat,
    onClick: (Int) -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    val peekBack1 = lerp(accentColor, if (taskyColors.isDark) Color.Black else Color.White, 0.34f)
    val peekBack2 = lerp(accentColor, if (taskyColors.isDark) Color.Black else Color.White, 0.56f)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
    ) {
        // Shaded stacked card 2 (offset 12dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .offset(y = 12.dp)
                .height(150.dp)
                .background(peekBack2, RoundedCornerShape(28.dp))
        )
        // Shaded stacked card 1 (offset 6dp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .offset(y = 6.dp)
                .height(150.dp)
                .background(peekBack1, RoundedCornerShape(28.dp))
        )

        // Main hero card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(156.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(accentColor, RoundedCornerShape(28.dp))
                .clickable(enabled = nextInfo != null) {
                    nextInfo?.let { onClick(it.task.id) }
                }
                .testTag("next_reminder_hero_card")
        ) {
            // Decorative geometric shapes on the right
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 34.dp, y = (-12).dp)
                    .size(136.dp)
                    .background(Color.White.copy(alpha = 0.14f), CircleShape)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-18).dp, y = 24.dp)
                    .size(46.dp)
                    .rotate(18f)
                    .background(PastelPink.copy(alpha = 0.90f), RoundedCornerShape(14.dp))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = (-62).dp, y = 22.dp)
                    .size(26.dp)
                    .background(PastelYellow, CircleShape)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-74).dp, y = 18.dp)
                    .size(14.dp)
                    .background(PastelBlue, CircleShape)
            )

            if (nextInfo == null) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(22.dp),
                    verticalArrangement = Arrangement.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.22f)
                    ) {
                        Text(
                            text = "All clear",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = onAccent,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "No reminders. Enjoy the calm.",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = onAccent,
                        maxLines = 2
                    )
                }
            } else {
                val task = nextInfo.task
                val remainingText = formatRemainingTime(nextInfo.triggerTimeMillis - nowMillis)
                val isRepeating = !task.isStatic && RecurrenceUtils.isRepeating(task)
                val repeatText = if (isRepeating) {
                    val label = RecurrenceUtils.repeatLabel(task.repeatRule, task.repeatInterval)
                    if (label.isNotBlank()) " · ${label.lowercase()}" else ""
                } else ""
                val chipText = buildString {
                    append(task.categoryName.ifBlank { "Reminder" })
                    append(" · ")
                    append(timeFormatter.format(Date(nextInfo.triggerTimeMillis)))
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 20.dp, end = 76.dp, top = 18.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White
                    ) {
                        Text(
                            text = chipText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = PastelInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontSize = 23.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = onAccent,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isRepeating) {
                            RepeatIconBadge(
                                repeatRule = task.repeatRule,
                                repeatInterval = task.repeatInterval,
                                onColoredCard = true,
                                iconSize = 13.dp
                            )
                        }
                        Text(
                            text = "$remainingText$repeatText",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = onAccent.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                        .size(44.dp)
                        .background(Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open reminder details",
                        tint = PastelInk,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

private fun formatRemainingTime(diffMs: Long): String {
    if (diffMs <= 0L) return "Due now"
    val totalMinutes = (diffMs / 60_000L).coerceAtLeast(1L)
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val minutes = totalMinutes % 60
    return when {
        days > 0 -> "in ${days} d ${hours} h"
        hours > 0 && minutes > 0 -> "in $hours h $minutes min"
        hours > 0 -> "in $hours h"
        else -> "in $minutes min"
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskDashboardItem(
    task: Task,
    accentColor: Color,
    onCheckedChange: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    timeFormat24h: Boolean = false,
    onLongClick: (() -> Unit)? = null
) {
    val taskyColors = LocalTaskyColors.current
    val now = System.currentTimeMillis()
    val timePattern = if (timeFormat24h) "HH:mm" else "h:mm a"
    val timeStr = remember(task.startTime, task.hasTime, timePattern) {
        if (task.hasTime) SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(task.startTime)) else null
    }
    val isRepeating = !task.isStatic && RecurrenceUtils.isRepeating(task)
    val isOverdue = !task.isStatic && !task.isCompleted && !isRepeating && (
        (task.hasTime && task.startTime < now) ||
            (!task.hasTime && task.dueDate < Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis)
        )

    val subtitleText = buildString {
        append(task.categoryName.ifBlank { "Task" })
        append(" · ")
        when {
            task.isCompleted -> append("Done")
            isOverdue -> append("Overdue")
            timeStr != null -> append(timeStr)
            else -> append("Anytime")
        }
    }

    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 66.dp)
            .clip(shape)
            .background(taskyColors.card, shape)
            .border(1.dp, taskyColors.divider, shape)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
            .padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CategoryPastelIcon(
            categoryName = task.categoryName.ifBlank { "Task" },
            size = 42.dp,
            cornerRadius = 14.dp
        )

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null
                    ),
                    color = if (task.isCompleted) taskyColors.muted else taskyColors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (isRepeating) {
                    RepeatIconBadge(
                        repeatRule = task.repeatRule,
                        repeatInterval = task.repeatInterval,
                        onColoredCard = false,
                        iconSize = 15.dp
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isOverdue && !task.isCompleted) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = taskyColors.dangerText,
                        modifier = Modifier.size(13.dp)
                    )
                }
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 12.sp,
                        fontWeight = if (isOverdue && !task.isCompleted) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isOverdue && !task.isCompleted) taskyColors.dangerText else taskyColors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        TaskyCircularCheckbox(
            checked = task.isCompleted,
            onToggle = onCheckedChange,
            accentColor = accentColor
        )
    }
}
