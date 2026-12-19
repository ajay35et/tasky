package com.example.ui.legacy.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.Task
import com.example.ui.TaskViewModel
import com.example.ui.legacy.components.CategoryIcon
import com.example.ui.legacy.components.checkReminderHealth
import com.example.ui.legacy.components.openBatteryOptimizationSettings
import com.example.ui.legacy.components.openExactAlarmSettings
import com.example.ui.legacy.components.openFullScreenIntentSettings
import com.example.ui.legacy.components.openNotificationSettings
import com.example.ui.legacy.components.openOverlaySettings
import com.example.ui.legacy.theme.*
import kotlinx.coroutines.delay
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
    val nextInfo by viewModel.nextReminderInfo.collectAsState()
    val reminderSetupPromptShown by viewModel.reminderSetupPromptShown.collectAsState()
    val username by viewModel.username.collectAsState()
    val availableUpdate by viewModel.availableUpdate.collectAsState()
    val availableUpdateIsBeta by viewModel.availableUpdateIsBeta.collectAsState()
    val taskyColors = LocalTaskyColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    var longPressedTask by remember { mutableStateOf<Task?>(null) }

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

    var showSetupPromptDialog by remember { mutableStateOf(false) }
    LaunchedEffect(tasks, reminderSetupPromptShown, health) {
        val hasTaskWithReminder = tasks.any { it.reminderOffsetMinutes >= 0 && !it.isArchived }
        if (hasTaskWithReminder && !reminderSetupPromptShown && !health.allHealthy) {
            showSetupPromptDialog = true
        }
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
        if (clean.isEmpty()) "AJ"
        else {
            val words = clean.split(" ").filter { it.isNotBlank() }
            if (words.size > 1) {
                "${words[0].take(1)}${words[1].take(1)}".uppercase()
            } else {
                clean.take(2).uppercase()
            }
        }
    }

    val accentColor = MaterialTheme.colorScheme.primary

    // Time-of-day greeting
    val greeting = remember(username) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        when (hour) {
            in 5..11 -> "Good morning, $username"
            in 12..16 -> "Good afternoon, $username"
            in 17..21 -> "Good evening, $username"
            else -> "Late night, $username"
        }
    }

    val todayDateStr = remember {
        val df = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
        df.format(Calendar.getInstance().time)
    }

    // Compute task counts
    val todayStart = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val todayEnd = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis

    val todayTasks = remember(tasks) {
        tasks.filter {
            val t = if (it.hasTime) it.startTime else it.dueDate
            t in todayStart..todayEnd && !it.isArchived
        }
    }

    val completedToday = remember(todayTasks) {
        todayTasks.count { it.isCompleted }
    }

    val overallPending = remember(tasks) {
        tasks.count { !it.isCompleted && !it.isArchived }
    }

    val missedTasks = remember(tasks) {
        tasks.filter {
            val t = if (it.hasTime) it.startTime else it.dueDate
            !it.isCompleted && t < todayStart && !it.isArchived
        }
    }

    // Progress percentage
    val rawProgressPercent = remember(todayTasks, completedToday) {
        if (todayTasks.isEmpty()) 0f else completedToday.toFloat() / todayTasks.size.toFloat()
    }
    val progressDisplayPct = remember(todayTasks, completedToday) {
        if (todayTasks.isEmpty()) 100 else ((completedToday * 100f) / todayTasks.size).toInt()
    }

    val statusLine = remember(todayTasks, completedToday) {
        when {
            todayTasks.isEmpty() -> "No reminders. Enjoy the calm."
            completedToday == 0 -> "Let's get started"
            rawProgressPercent >= 1f -> "All done! Today is yours"
            rawProgressPercent >= 0.7f -> "Almost there 🔥"
            else -> "Keep going"
        }
    }

    val animatedProgress by animateFloatAsState(
        targetValue = if (todayTasks.isEmpty()) 1f else rawProgressPercent,
        animationSpec = tween(
            durationMillis = if (animationsEnabled) 450 else 0,
            easing = EaseInOutSine
        ),
        label = "progress"
    )

    // Auto-cycling hero gradient (Losing -> Morning -> Win -> Losing, 24000ms linear)
    val cycleProgress = if (animationsEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "hero_gradient")
        val anim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 24000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "hero_cycle"
        )
        anim
    } else {
        1f
    }

    val sceneList = remember { listOf(LosingGradient, MorningGradient, WinGradient, LosingGradient) }
    val sceneIndex = cycleProgress.toInt().coerceIn(0, 2)
    val sceneFraction = cycleProgress - sceneIndex
    val bgBase = MaterialTheme.colorScheme.background
    val heroAlpha = if (taskyColors.isDark) 0.75f else 0.22f
    val topColor = lerp(sceneList[sceneIndex][0], sceneList[sceneIndex + 1][0], sceneFraction).copy(alpha = heroAlpha)
    val midColor = lerp(sceneList[sceneIndex][1], sceneList[sceneIndex + 1][1], sceneFraction).copy(alpha = heroAlpha * 0.65f)
    val bottomScene = lerp(sceneList[sceneIndex][2], sceneList[sceneIndex + 1][2], sceneFraction).copy(alpha = heroAlpha * 0.25f)

    Scaffold(
        containerColor = bgBase,
        floatingActionButton = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val updateRelease = availableUpdate
                AnimatedVisibility(
                    visible = updateRelease != null,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    val updateInteraction = remember { MutableInteractionSource() }
                    val isBeta = availableUpdateIsBeta || updateRelease?.isPrerelease == true
                    val badgeColor = if (isBeta) InfoBlue else accentColor
                    val buttonBg = if (taskyColors.isDark) {
                        taskyColors.cardElevated
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                    val tooltipLabel = updateRelease?.let {
                        "Update available v${it.latestVersionName}"
                    } ?: "Update available"
                    val pulseScale = if (animationsEnabled) {
                        val pulseTransition = rememberInfiniteTransition(label = "update_fab_pulse")
                        val anim by pulseTransition.animateFloat(
                            initialValue = 1.0f,
                            targetValue = 1.08f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                                repeatMode = RepeatMode.Reverse
                            ),
                            label = "update_fab_scale"
                        )
                        anim
                    } else {
                        1.0f
                    }
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
                        tooltip = {
                            PlainTooltip {
                                Text(tooltipLabel)
                            }
                        },
                        state = rememberTooltipState()
                    ) {
                        Surface(
                            onClick = { viewModel.reopenUpdateDialog() },
                            interactionSource = updateInteraction,
                            shape = CircleShape,
                            color = buttonBg,
                            border = BorderStroke(1.5.dp, badgeColor.copy(alpha = 0.85f)),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .size(48.dp)
                                .graphicsLayer {
                                    scaleX = pulseScale
                                    scaleY = pulseScale
                                }
                                .taskyPressScale(updateInteraction)
                                .testTag("update_available_fab_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SystemUpdate,
                                    contentDescription = tooltipLabel,
                                    tint = badgeColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(top = 8.dp, end = 8.dp)
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(DangerCrimson)
                                        .border(1.dp, buttonBg, CircleShape)
                                )
                            }
                        }
                    }
                }

                val fabInteraction = remember { MutableInteractionSource() }
                FloatingActionButton(
                    onClick = onNavigateToCreateTask,
                    interactionSource = fabInteraction,
                    containerColor = accentColor,
                    contentColor = OnGoldDark,
                    shape = CircleShape,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
                    modifier = Modifier
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(BrandAmber.copy(alpha = 0.35f), Color.Transparent),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = size.maxDimension * 0.85f
                                ),
                                radius = size.maxDimension * 0.85f,
                                center = Offset(size.width / 2f, size.height / 2f)
                            )
                        }
                        .taskyPressScale(fabInteraction)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = "Add task")
                }
            }
        },
        bottomBar = {
            TaskyBottomBar(
                currentTab = TaskyTab.HOME,
                onNavigateToHome = {},
                onNavigateToCalendar = onNavigateToCalendar,
                onNavigateToTasks = onNavigateToTasks
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgBase)
        ) {
            // Top auto-cycling hero gradient melting into background
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(290.dp)
                    .background(
                        brush = Brush.verticalGradient(
                            0.0f to topColor,
                            0.35f to midColor,
                            0.68f to bottomScene,
                            1.0f to bgBase
                        )
                    )
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = innerPadding.calculateBottomPadding()),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    start = 16.dp,
                    end = 16.dp,
                    bottom = 96.dp
                ),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                item {
                    TaskyStaggeredReveal(index = 0) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = todayDateStr,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accentColor
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = greeting,
                                    style = MaterialTheme.typography.headlineLarge,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.testTag("dashboard_greeting")
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = statusLine,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                            }

                            Spacer(modifier = Modifier.width(12.dp))

                            // Avatar button (48dp touch target)
                            val avatarInteraction = remember { MutableInteractionSource() }
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .taskyPressScale(avatarInteraction)
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.16f), shape = CircleShape)
                                    .border(1.5.dp, accentColor, CircleShape)
                                    .clickable(
                                        interactionSource = avatarInteraction,
                                        indication = ripple(),
                                        onClick = onNavigateToSettings
                                    )
                                    .testTag("dashboard_avatar"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accentColor
                                )
                            }
                        }
                    }
                }

                // Overdue poster highlight if overdue tasks exist
                if (missedTasks.isNotEmpty()) {
                    item {
                        TaskyStaggeredReveal(index = 1) {
                            TaskyPosterCard(
                                onClick = onNavigateToTasks,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        TaskyStatusPill(
                                            text = "${missedTasks.size} overdue",
                                            color = DangerCrimson,
                                            showPulseDot = true
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Overdue, finish it now",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = WarmWhite
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    TaskyIconBadge(
                                        icon = Icons.Filled.WarningAmber,
                                        tint = DangerCrimson,
                                        contentDescription = "Overdue"
                                    )
                                }
                            }
                        }
                    }
                }

                // Next Reminder Card
                item {
                    TaskyStaggeredReveal(index = 2) {
                        val currentNext = nextInfo
                        val nextTask = currentNext?.task
                        TaskyCard(
                            onClick = if (nextTask != null) {
                                { onNavigateToTaskDetails(nextTask.id) }
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "Next reminder",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = taskyColors.textSecondary
                                        )
                                        if (currentNext != null) {
                                            val formattedTime = formatReminderTimestamp(currentNext.triggerTimeMillis)
                                            val pillLabel = if (currentNext.isSnoozed) "Snoozed · $formattedTime" else formattedTime
                                            TaskyStatusPill(
                                                text = pillLabel,
                                                color = accentColor,
                                                showPulseDot = true
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = nextTask?.title ?: "All caught up",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (currentNext != null) {
                                        val countdown = formatCountdown(currentNext.triggerTimeMillis - nowMillis)
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            AnimatedContent(
                                                targetState = countdown,
                                                transitionSpec = {
                                                    fadeIn(tween(180)) togetherWith fadeOut(tween(150))
                                                },
                                                label = "next_countdown"
                                            ) { text ->
                                                Text(
                                                    text = text,
                                                    style = MaterialTheme.typography.labelLarge.tnum(FontWeight.Bold),
                                                    color = accentColor
                                                )
                                            }
                                            if (!nextTask?.description.isNullOrBlank()) {
                                                Text(
                                                    text = "· ${nextTask?.description}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = taskyColors.textSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "No reminders. Enjoy the calm.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = taskyColors.textSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                if (nextTask != null) {
                                    CategoryIcon(
                                        categoryName = nextTask.categoryName.ifBlank { null },
                                        size = 44.dp,
                                        animated = false
                                    )
                                } else {
                                    TaskyIconBadge(
                                        icon = Icons.Filled.NotificationsActive,
                                        tint = accentColor,
                                        contentDescription = "Next reminder"
                                    )
                                }
                            }
                        }
                    }
                }

                // Daily Goal + Tasks Left & Streak
                item {
                    TaskyStaggeredReveal(index = 3) {
                        val ringColor = if (missedTasks.isNotEmpty()) DangerRed else accentColor
                        val streakStats = remember(tasks) { calculateStreak(tasks) }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Left Daily Goal Ring Card
                            TaskyCard(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                contentPadding = PaddingValues(18.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(104.dp)
                                            .drawBehind {
                                                drawCircle(
                                                    brush = Brush.radialGradient(
                                                        colors = listOf(ringColor.copy(alpha = 0.22f), Color.Transparent),
                                                        center = Offset(size.width / 2f, size.height / 2f),
                                                        radius = size.maxDimension * 0.72f
                                                    ),
                                                    radius = size.maxDimension * 0.72f,
                                                    center = Offset(size.width / 2f, size.height / 2f)
                                                )
                                            }
                                    ) {
                                        val trackColor = if (taskyColors.isDark) TrackWhite12 else taskyColors.hairlineSoft
                                        Canvas(modifier = Modifier.fillMaxSize().padding(6.dp)) {
                                            drawArc(
                                                color = trackColor,
                                                startAngle = 0f,
                                                sweepAngle = 360f,
                                                useCenter = false,
                                                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                            drawArc(
                                                color = ringColor,
                                                startAngle = -90f,
                                                sweepAngle = animatedProgress * 360f,
                                                useCenter = false,
                                                style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                                            )
                                        }
                                        TaskyAnimatedNumber(
                                            targetValue = progressDisplayPct,
                                            suffix = "%",
                                            style = MaterialTheme.typography.titleLarge.tnum(FontWeight.Black),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Daily goal",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = taskyColors.textSecondary
                                    )
                                }
                            }

                            // Right Column (Tasks Left + Day Streak)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                TaskyCard(
                                    onClick = onNavigateToTasks,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentPadding = PaddingValues(16.dp)
                                ) {
                                    TaskyAnimatedNumber(
                                        targetValue = overallPending,
                                        style = MaterialTheme.typography.headlineLarge.tnum(FontWeight.Black),
                                        color = accentColor
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "Tasks left",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = taskyColors.textSecondary
                                    )
                                }

                                TaskyCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentPadding = PaddingValues(16.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TaskyAnimatedNumber(
                                            targetValue = streakStats.currentStreak,
                                            style = MaterialTheme.typography.headlineLarge.tnum(FontWeight.Black),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Icon(
                                            imageVector = Icons.Filled.LocalFireDepartment,
                                            contentDescription = "Streak",
                                            tint = BrandGold,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "${streakStats.currentStreak}-day streak 🔥",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = taskyColors.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Today's Tasks Section Header
                item {
                    TaskyStaggeredReveal(index = 4) {
                        TaskySectionHeader(
                            title = "Today's tasks",
                            trailingText = "View all",
                            onTrailingClick = onNavigateToTasks,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                if (todayTasks.isEmpty()) {
                    item {
                        TaskyStaggeredReveal(index = 5) {
                            TaskyCard(
                                modifier = Modifier.fillMaxWidth(),
                                contentPadding = PaddingValues(28.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    TaskyIconBadge(
                                        icon = Icons.Filled.CheckCircleOutline,
                                        tint = accentColor,
                                        contentDescription = "No tasks",
                                        size = 54.dp
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Nothing here yet. Add a new task?",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = taskyColors.textSecondary
                                    )
                                    Spacer(modifier = Modifier.height(14.dp))
                                    TaskyOutlinedButton(
                                        text = "Add task",
                                        onClick = onNavigateToCreateTask,
                                        icon = Icons.Filled.Add
                                    )
                                }
                            }
                        }
                    }
                } else {
                    itemsIndexed(todayTasks, key = { _, t -> t.id }) { idx, task ->
                        TaskyStaggeredReveal(index = 5 + idx) {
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
                com.example.receiver.TaskAlarmScheduler(context).cancelAlarm(selectedTask)
                viewModel.deleteTask(selectedTask)
                longPressedTask = null
            }
        )
    }

    if (showSetupPromptDialog) {
        AlertDialog(
            onDismissRequest = {
                showSetupPromptDialog = false
                viewModel.markReminderSetupPromptShown()
            },
            containerColor = taskyColors.cardElevated,
            shape = RoundedCornerShape(28.dp),
            title = {
                Text(
                    text = "Keep reminders reliable",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Allow these permissions so reminders ring on time and pop up reliably:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = taskyColors.textSecondary
                    )
                    if (!health.notificationsAllowed) {
                        SetupPermissionActionRow(
                            label = "Notifications allowed",
                            accentColor = accentColor,
                            onClick = { openNotificationSettings(context) }
                        )
                    }
                    if (!health.exactAlarmsAllowed) {
                        SetupPermissionActionRow(
                            label = "Exact alarms allowed",
                            accentColor = accentColor,
                            onClick = { openExactAlarmSettings(context) }
                        )
                    }
                    if (!health.overlayAllowed) {
                        SetupPermissionActionRow(
                            label = "Display over other apps",
                            accentColor = accentColor,
                            onClick = { openOverlaySettings(context) }
                        )
                    }
                    if (!health.fullScreenIntentAllowed) {
                        SetupPermissionActionRow(
                            label = "Full-screen alerts",
                            accentColor = accentColor,
                            onClick = { openFullScreenIntentSettings(context) }
                        )
                    }
                    if (!health.batteryOptimizationOff) {
                        SetupPermissionActionRow(
                            label = "Battery optimisation off",
                            accentColor = accentColor,
                            onClick = { openBatteryOptimizationSettings(context) }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "On Xiaomi, Oppo, Vivo & Realme phones: allow auto-start and set battery to No restrictions.",
                        style = MaterialTheme.typography.bodySmall,
                        color = taskyColors.textSecondary
                    )
                }
            },
            confirmButton = {
                TaskyPrimaryButton(
                    text = "Done",
                    onClick = {
                        showSetupPromptDialog = false
                        viewModel.markReminderSetupPromptShown()
                    }
                )
            },
            dismissButton = {
                TaskyOutlinedButton(
                    text = "Open Settings",
                    onClick = {
                        showSetupPromptDialog = false
                        viewModel.markReminderSetupPromptShown()
                        onNavigateToSettings()
                    }
                )
            }
        )
    }
}

@Composable
private fun SetupPermissionActionRow(
    label: String,
    accentColor: Color,
    onClick: () -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .background(taskyColors.cardSubtle, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        TaskyStatusPill(
            text = "Allow",
            color = accentColor,
            onClick = onClick
        )
    }
}

private fun formatReminderTimestamp(triggerTimeMillis: Long): String {
    val nowCal = Calendar.getInstance()
    val targetCal = Calendar.getInstance().apply { timeInMillis = triggerTimeMillis }
    val isSameDay = nowCal.get(Calendar.YEAR) == targetCal.get(Calendar.YEAR) &&
        nowCal.get(Calendar.DAY_OF_YEAR) == targetCal.get(Calendar.DAY_OF_YEAR)
    val pattern = if (isSameDay) "h:mm a" else "h:mm a · MMM d"
    return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(triggerTimeMillis))
}

private fun formatCountdown(diffMillis: Long): String {
    if (diffMillis <= 0L) return "Due now"
    val totalMinutes = (diffMillis / 60_000L).toInt()
    if (totalMinutes < 1) return "in <1m"
    val days = totalMinutes / (24 * 60)
    val hours = (totalMinutes % (24 * 60)) / 60
    val mins = totalMinutes % 60
    return when {
        days > 0 -> if (hours > 0) "in ${days}d ${hours}h" else "in ${days}d"
        hours > 0 -> if (mins > 0) "in ${hours}h ${mins}m" else "in ${hours}h"
        else -> "in ${mins}m"
    }
}

@Composable
fun TaskDashboardItem(
    task: Task,
    accentColor: Color,
    onCheckedChange: (Boolean) -> Unit,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onPostponeClick: (() -> Unit)? = null,
    onIgnoreClick: (() -> Unit)? = null
) {
    var isExpanded by remember { mutableStateOf(false) }
    val taskyColors = LocalTaskyColors.current
    val animationsEnabled = rememberAnimationsEnabled()

    val isCompleted = task.isCompleted

    // Row fades to 60% alpha when completed
    val rowAlpha by animateFloatAsState(
        targetValue = if (isCompleted) 0.6f else 1f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 250 else 0),
        label = "row_alpha"
    )

    // Checkbox pop: 1 -> 1.25 -> 1 spring
    val checkScale = remember { Animatable(1f) }
    LaunchedEffect(isCompleted) {
        if (animationsEnabled && isCompleted) {
            checkScale.snapTo(1f)
            checkScale.animateTo(1.25f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
            checkScale.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessLow))
        } else {
            checkScale.snapTo(1f)
        }
    }

    // Strike-through sweeps left to right (250ms)
    val strikeProgress by animateFloatAsState(
        targetValue = if (isCompleted) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 250 else 0, easing = EaseInOutSine),
        label = "strike_sweep"
    )

    val priorityColor = when (task.priority) {
        "CRITICAL" -> DangerCrimson
        "HIGH" -> BrandAmber
        "MEDIUM" -> taskyColors.winGreen
        else -> InfoBlue
    }
    val priorityLabel = task.priority.lowercase().replaceFirstChar { it.uppercase() }

    val borderColor = if (!isCompleted && (task.priority == "CRITICAL" || task.priority == "HIGH")) {
        priorityColor.copy(alpha = 0.45f)
    } else {
        taskyColors.hairlineSoft
    }

    TaskyCard(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = rowAlpha },
        containerColor = MaterialTheme.colorScheme.surface,
        borderColor = borderColor,
        contentPadding = PaddingValues(16.dp),
        onClick = { isExpanded = !isExpanded },
        onLongClick = onLongClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Checkbox with 48dp touch target + pop spring
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable { onCheckedChange(!isCompleted) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .graphicsLayer {
                            scaleX = checkScale.value
                            scaleY = checkScale.value
                        }
                        .background(
                            color = if (isCompleted) accentColor else Color.Transparent,
                            shape = CircleShape
                        )
                        .border(
                            width = 2.dp,
                            color = if (isCompleted) accentColor else taskyColors.hairlineStrong,
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isCompleted) {
                        Icon(
                            imageVector = Icons.Filled.Check,
                            contentDescription = "Done",
                            tint = OnGoldDark,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(2.dp))

            CategoryIcon(
                categoryName = task.categoryName,
                size = 40.dp,
                animated = false
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                val titleColor = MaterialTheme.colorScheme.onSurface
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.drawWithContent {
                        drawContent()
                        if (strikeProgress > 0f) {
                            val y = size.height / 2f
                            drawLine(
                                color = titleColor.copy(alpha = 0.85f),
                                start = Offset(0f, y),
                                end = Offset(size.width * strikeProgress, y),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                )

                Spacer(modifier = Modifier.height(3.dp))

                val infoText = buildString {
                    if (task.categoryName.isNotBlank()) {
                        append(task.categoryName)
                    }
                    if (task.dueDate > 0) {
                        if (isNotEmpty()) append(" · ")
                        val formattedDate = SimpleDateFormat("MMM d", Locale.getDefault()).format(task.dueDate)
                        append(formattedDate)
                    }
                    if (task.hasTime) {
                        if (isNotEmpty()) append(" · ")
                        val formattedTime = SimpleDateFormat("h:mm a", Locale.getDefault()).format(task.startTime)
                        append(formattedTime)
                    }
                }

                Text(
                    text = infoText,
                    style = MaterialTheme.typography.bodySmall.tnum(FontWeight.Normal),
                    color = taskyColors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            TaskyStatusPill(
                text = priorityLabel,
                color = priorityColor
            )
        }

        AnimatedVisibility(
            visible = isExpanded,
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
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!isCompleted) {
                        TaskyStatusPill(
                            text = "Done",
                            color = taskyColors.winGreen,
                            onClick = {
                                isExpanded = false
                                onCheckedChange(true)
                            }
                        )
                    }

                    if (onPostponeClick != null) {
                        TaskyStatusPill(
                            text = "Tomorrow",
                            color = BrandAmber,
                            onClick = {
                                isExpanded = false
                                onPostponeClick()
                            }
                        )
                    }

                    if (onIgnoreClick != null) {
                        TaskyStatusPill(
                            text = "Skip",
                            color = DangerCrimson,
                            onClick = {
                                isExpanded = false
                                onIgnoreClick()
                            }
                        )
                    }

                    Spacer(modifier = Modifier.weight(1f))

                    IconButton(
                        onClick = {
                            isExpanded = false
                            onClick()
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = "Details",
                            tint = accentColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

data class StreakStats(
    val currentStreak: Int,
    val longestStreak: Int
)

fun calculateStreak(tasks: List<Task>): StreakStats {
    val completedDates = tasks
        .filter { it.isCompleted && !it.isArchived }
        .map {
            val cal = Calendar.getInstance().apply { timeInMillis = it.updatedDate }
            cal.set(Calendar.HOUR_OF_DAY, 0)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
            cal.set(Calendar.MILLISECOND, 0)
            cal.timeInMillis
        }
        .distinct()
        .sorted()

    if (completedDates.isEmpty()) return StreakStats(0, 0)

    var currentStreak = 0
    var longestStreak = 0
    var tempStreak = 1

    val todayCal = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val todayStart = todayCal.timeInMillis
    todayCal.add(Calendar.DAY_OF_YEAR, -1)
    val yesterdayStart = todayCal.timeInMillis

    val hasCompletedTodayOrYesterday = completedDates.any { it == todayStart || it == yesterdayStart }

    for (i in 1 until completedDates.size) {
        val diff = completedDates[i] - completedDates[i - 1]
        val oneDayMillis = 24 * 60 * 60 * 1000L
        if (diff in (oneDayMillis - 1000)..(oneDayMillis + 1000)) {
            tempStreak++
        } else if (diff > oneDayMillis) {
            if (tempStreak > longestStreak) {
                longestStreak = tempStreak
            }
            tempStreak = 1
        }
    }
    if (tempStreak > longestStreak) {
        longestStreak = tempStreak
    }

    if (hasCompletedTodayOrYesterday) {
        var currentTemp = 1
        val reversedDates = completedDates.reversed()
        val oneDayMillis = 24 * 60 * 60 * 1000L
        for (i in 1 until reversedDates.size) {
            val diff = reversedDates[i - 1] - reversedDates[i]
            if (diff in (oneDayMillis - 1000)..(oneDayMillis + 1000)) {
                currentTemp++
            } else if (diff > oneDayMillis) {
                break
            }
        }
        currentStreak = currentTemp
    } else {
        currentStreak = 0
    }

    return StreakStats(currentStreak, longestStreak.coerceAtLeast(currentStreak))
}
