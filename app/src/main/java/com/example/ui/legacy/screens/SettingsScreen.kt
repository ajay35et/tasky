package com.example.ui.legacy.screens

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.backup.BackupManager
import com.example.data.backup.ExportBackupResult
import com.example.data.backup.ImportBackupResult
import com.example.ui.TaskViewModel
import com.example.ui.UpdateUiState
import com.example.ui.legacy.components.checkReminderHealth
import com.example.ui.legacy.components.openBatteryOptimizationSettings
import com.example.ui.legacy.components.openExactAlarmSettings
import com.example.ui.legacy.components.openFullScreenIntentSettings
import com.example.ui.legacy.components.openNotificationSettings
import com.example.ui.legacy.components.openOverlaySettings
import com.example.ui.legacy.theme.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: TaskViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val currentTheme by viewModel.theme.collectAsState()
    val accentHex by viewModel.accentColor.collectAsState()
    val vibrationEnabled by viewModel.vibrationEnabled.collectAsState()
    val firstDayPref by viewModel.firstDayOfWeek.collectAsState()
    val isBiometricEnabled by viewModel.biometricLock.collectAsState()
    val username by viewModel.username.collectAsState()
    val betaTesterEnabled by viewModel.betaTesterEnabled.collectAsState()
    val autoUpdateNotificationsEnabled by viewModel.autoUpdateNotificationsEnabled.collectAsState()
    val lastUpdateCheckTime by viewModel.lastUpdateCheckTime.collectAsState()
    val updateUiState by viewModel.updateUiState.collectAsState()
    val backupInProgress by viewModel.backupInProgress.collectAsState()

    val accentColor = MaterialTheme.colorScheme.primary
    val taskyColors = LocalTaskyColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            viewModel.exportEncryptedBackup(uri) { result ->
                val message = when (result) {
                    is ExportBackupResult.Success -> {
                        val noun = if (result.exportedTaskCount == 1) "task" else "tasks"
                        "Exported ${result.exportedTaskCount} $noun to .tasky file"
                    }
                    is ExportBackupResult.Error -> result.message
                }
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(message)
                }
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importEncryptedBackup(uri) { result ->
                val message = when (result) {
                    is ImportBackupResult.Success -> {
                        val taskNoun = if (result.importedTaskCount == 1) "task" else "tasks"
                        val dupNoun = if (result.skippedDuplicateTaskCount == 1) "duplicate" else "duplicates"
                        "Imported ${result.importedTaskCount} new $taskNoun (${result.skippedDuplicateTaskCount} $dupNoun skipped)"
                    }
                    is ImportBackupResult.Error -> result.message
                }
                coroutineScope.launch {
                    snackbarHostState.showSnackbar(message)
                }
            }
        }
    }

    var showClearHistoryDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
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
            TaskyStaggeredReveal(index = 0) {
                TaskyScreenHeader(
                    eyebrow = "Preferences",
                    title = "Settings",
                    trailing = {
                        IconButton(onClick = onNavigateBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                )
            }

            // Profile & Account
            var showEditNameDialog by remember { mutableStateOf(false) }
            var editNameValue by remember(username) { mutableStateOf(username) }

            TaskyStaggeredReveal(index = 1) {
                TaskyCard {
                    TaskySectionHeader(title = "Profile")
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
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
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .background(accentColor.copy(alpha = 0.16f), shape = CircleShape)
                                    .border(1.dp, accentColor.copy(alpha = 0.5f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initials,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = accentColor
                                )
                            }

                            Column {
                                Text(
                                    text = "Display name",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                                Text(
                                    text = username,
                                    style = MaterialTheme.typography.titleLarge
                                )
                            }
                        }

                        IconButton(
                            onClick = {
                                editNameValue = username
                                showEditNameDialog = true
                            },
                            modifier = Modifier.testTag("edit_profile_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit username", tint = accentColor)
                        }
                    }
                }
            }

            if (showEditNameDialog) {
                AlertDialog(
                    onDismissRequest = { showEditNameDialog = false },
                    containerColor = taskyColors.cardElevated,
                    shape = RoundedCornerShape(28.dp),
                    title = { Text("Update name", style = MaterialTheme.typography.titleLarge) },
                    text = {
                        Column {
                            Text(
                                "Choose how your name appears on the home screen.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = taskyColors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            OutlinedTextField(
                                value = editNameValue,
                                onValueChange = { editNameValue = it },
                                label = { Text("Name") },
                                singleLine = true,
                                shape = RoundedCornerShape(20.dp),
                                colors = taskyTextFieldColors(accentColor),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("username_input_field")
                            )
                        }
                    },
                    confirmButton = {
                        TaskyPrimaryButton(
                            text = "Save",
                            onClick = {
                                if (editNameValue.isNotBlank()) {
                                    viewModel.updateUsername(editNameValue.trim())
                                }
                                showEditNameDialog = false
                            },
                            modifier = Modifier.testTag("save_username_button")
                        )
                    },
                    dismissButton = {
                        TaskyOutlinedButton(
                            text = "Cancel",
                            onClick = { showEditNameDialog = false },
                            modifier = Modifier.testTag("cancel_username_button")
                        )
                    }
                )
            }

            // Theme Configuration (Collapsible Dropdown, collapsed by default)
            TaskyStaggeredReveal(index = 2) {
                var appearanceExpanded by remember { mutableStateOf(false) }
                val appearanceArrowRotation by animateFloatAsState(
                    targetValue = if (appearanceExpanded) 180f else 0f,
                    label = "appearance_arrow_rotation"
                )

                TaskyCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { appearanceExpanded = !appearanceExpanded }
                            .padding(vertical = 4.dp)
                            .testTag("appearance_dropdown_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaskySectionHeader(
                            title = "Appearance",
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (appearanceExpanded) "Collapse appearance" else "Expand appearance",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(24.dp)
                                .rotate(appearanceArrowRotation)
                        )
                    }

                    AnimatedVisibility(
                        visible = appearanceExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(12.dp))

                            val themes = listOf(
                                "SYSTEM" to "System default",
                                "LIGHT" to "Warm cream (Light)",
                                "DARK" to "Warm obsidian (Dark)",
                                "AMOLED" to "AMOLED black"
                            )
                            themes.forEachIndexed { idx, (key, label) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { viewModel.updateTheme(key) }
                                        .padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        TaskyIconBadge(
                                            icon = when (key) {
                                                "LIGHT" -> Icons.Filled.LightMode
                                                "AMOLED" -> Icons.Filled.Contrast
                                                "SYSTEM" -> Icons.Filled.BrightnessAuto
                                                else -> Icons.Filled.DarkMode
                                            },
                                            tint = if (currentTheme == key) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                            contentDescription = label
                                        )
                                        Text(label, style = MaterialTheme.typography.bodyLarge)
                                    }
                                    RadioButton(
                                        selected = currentTheme == key,
                                        onClick = { viewModel.updateTheme(key) },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = accentColor,
                                            unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                                if (idx < themes.lastIndex) {
                                    HorizontalDivider(color = taskyColors.hairlineSoft)
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            HorizontalDivider(color = taskyColors.hairlineSoft)
                            Spacer(modifier = Modifier.height(14.dp))

                            Text(
                                text = "Accent colour",
                                style = MaterialTheme.typography.labelMedium,
                                color = taskyColors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val colors = listOf(
                                    "#FFD642" to "Gold",
                                    "#FF5722" to "Orange",
                                    "#528FF0" to "Blue",
                                    "#83D65C" to "Green",
                                    "#9C27B0" to "Purple"
                                )

                                colors.forEach { (hex, name) ->
                                    val isSelected = accentHex.equals(hex, ignoreCase = true) ||
                                        (hex == "#FFD642" && accentHex.equals("#FFD700", ignoreCase = true))
                                    val swatchColor = Color(android.graphics.Color.parseColor(hex))
                                    Box(
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(44.dp)
                                            .clip(CircleShape)
                                            .background(swatchColor, shape = CircleShape)
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.onBackground else taskyColors.hairlineSoft,
                                                shape = CircleShape
                                            )
                                            .clickable { viewModel.updateAccentColor(hex) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                Icons.Filled.Check,
                                                contentDescription = "Selected $name",
                                                tint = if (swatchColor.luminance() > 0.45f) OnGoldDark else WarmWhite,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // General Preferences
            TaskyStaggeredReveal(index = 3) {
                TaskyCard {
                    TaskySectionHeader(title = "Preferences")
                    Spacer(modifier = Modifier.height(14.dp))

                    // Vibration
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TaskyIconBadge(
                                icon = Icons.Filled.Vibration,
                                tint = accentColor,
                                contentDescription = "Vibration"
                            )
                            Column {
                                Text("Vibrate on alerts", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Vibrate the device during task reminders",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TaskySwitch(
                            checked = vibrationEnabled,
                            onCheckedChange = { viewModel.updateVibration(it) },
                            accentColor = accentColor
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = taskyColors.hairlineSoft)
                    Spacer(modifier = Modifier.height(12.dp))

                    // First day of week
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TaskyIconBadge(
                                icon = Icons.Filled.DateRange,
                                tint = accentColor,
                                contentDescription = "First day"
                            )
                            Column {
                                Text("First day of week", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    if (firstDayPref == 2) "Current: Monday" else "Current: Sunday",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1 to "Sun", 2 to "Mon").forEach { (dayVal, label) ->
                                val selected = firstDayPref == dayVal
                                Box(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) accentColor else taskyColors.cardSubtle,
                                            shape = CircleShape
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) accentColor else taskyColors.hairlineSoft,
                                            CircleShape
                                        )
                                        .clickable { viewModel.updateFirstDayOfWeek(dayVal) }
                                        .padding(horizontal = 14.dp, vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) OnGoldDark else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    HorizontalDivider(color = taskyColors.hairlineSoft)
                    Spacer(modifier = Modifier.height(12.dp))

                    // PIN / Biometric lock
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TaskyIconBadge(
                                icon = Icons.Filled.Lock,
                                tint = accentColor,
                                contentDescription = "Security lock"
                            )
                            Column {
                                Text("Security PIN lock", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Require security PIN upon opening Tasky",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        TaskySwitch(
                            checked = isBiometricEnabled,
                            onCheckedChange = { viewModel.updateBiometricLock(it) },
                            accentColor = accentColor
                        )
                    }
                }
            }

            // Backup & Security
            TaskyStaggeredReveal(index = 4) {
                TaskyCard {
                    TaskySectionHeader(title = "Backup & storage")
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TaskyIconBadge(
                            icon = Icons.Filled.Storage,
                            tint = InfoBlue,
                            contentDescription = "Backup"
                        )
                        Text(
                            text = "Export an encrypted .tasky snapshot offline, or merge-import one without losing existing tasks or settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = taskyColors.textSecondary
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TaskyPrimaryButton(
                            text = if (backupInProgress) "Working..." else "Export .tasky",
                            onClick = {
                                if (!backupInProgress) {
                                    exportBackupLauncher.launch(BackupManager.generateBackupFileName())
                                }
                            },
                            icon = Icons.Filled.CloudUpload,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_backup_button")
                        )

                        TaskyOutlinedButton(
                            text = "Merge import",
                            onClick = {
                                if (!backupInProgress) {
                                    importBackupLauncher.launch(arrayOf("application/octet-stream", "*/*"))
                                }
                            },
                            icon = Icons.Filled.CloudDownload,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_backup_button")
                        )
                    }
                }
            }

            // Permissions card (formerly Reminder health; live status refreshed ON_RESUME, collapsed by default)
            TaskyStaggeredReveal(index = 5) {
                val lifecycleOwner = LocalLifecycleOwner.current
                var health by remember { mutableStateOf(checkReminderHealth(context)) }
                var permissionsExpanded by remember { mutableStateOf(false) }
                val permissionsArrowRotation by animateFloatAsState(
                    targetValue = if (permissionsExpanded) 180f else 0f,
                    label = "permissions_arrow_rotation"
                )

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            health = checkReminderHealth(context)
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                TaskyCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { permissionsExpanded = !permissionsExpanded }
                            .padding(vertical = 4.dp)
                            .testTag("permissions_dropdown_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaskySectionHeader(
                            title = "Permissions",
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TaskyStatusPill(
                                text = if (health.allHealthy) "All ready" else "${health.missingCount} action needed",
                                color = if (health.allHealthy) taskyColors.winGreen else DangerCrimson,
                                showPulseDot = !health.allHealthy
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (permissionsExpanded) "Collapse permissions" else "Expand permissions",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(24.dp)
                                    .rotate(permissionsArrowRotation)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = permissionsExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "All five permissions keep reminders firing on time with pop-up alerts even when your screen is locked or your phone restarts.",
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.textSecondary
                            )
                            Spacer(modifier = Modifier.height(14.dp))

                            val notifSubtitle = when {
                                !health.notificationsEnabled -> "Notifications are disabled for Tasky"
                                health.blockedReminderChannels > 0 -> "${health.blockedReminderChannels} reminder channel(s) muted"
                                else -> "Notifications & channels enabled"
                            }
                            ReminderHealthRow(
                                label = "Notifications allowed",
                                subtitle = notifSubtitle,
                                isHealthy = health.notificationsAllowed,
                                accentColor = accentColor,
                                onFixClick = { openNotificationSettings(context) }
                            )

                            HorizontalDivider(color = taskyColors.hairlineSoft)

                            ReminderHealthRow(
                                label = "Exact alarms allowed",
                                subtitle = if (health.exactAlarmsAllowed) "Fires on the exact scheduled minute" else "Required so alarms aren't delayed",
                                isHealthy = health.exactAlarmsAllowed,
                                accentColor = accentColor,
                                onFixClick = { openExactAlarmSettings(context) }
                            )

                            HorizontalDivider(color = taskyColors.hairlineSoft)

                            ReminderHealthRow(
                                label = "Display over other apps",
                                subtitle = if (health.overlayAllowed) "Pop-up reminder card can appear anytime" else "Needed to pop up over other apps",
                                isHealthy = health.overlayAllowed,
                                accentColor = accentColor,
                                onFixClick = { openOverlaySettings(context) },
                                modifier = Modifier.testTag("overlay_permission_button")
                            )

                            HorizontalDivider(color = taskyColors.hairlineSoft)

                            ReminderHealthRow(
                                label = "Full-screen alerts",
                                subtitle = if (health.fullScreenIntentAllowed) "Can wake and show alerts on lock screen" else "Allow full-screen notifications on lock screen",
                                isHealthy = health.fullScreenIntentAllowed,
                                accentColor = accentColor,
                                onFixClick = { openFullScreenIntentSettings(context) }
                            )

                            HorizontalDivider(color = taskyColors.hairlineSoft)

                            ReminderHealthRow(
                                label = "Battery optimisation off",
                                subtitle = if (health.batteryOptimizationOff) "Unrestricted background execution active" else "Disable battery limits to prevent missed alarms",
                                isHealthy = health.batteryOptimizationOff,
                                accentColor = accentColor,
                                onFixClick = { openBatteryOptimizationSettings(context) }
                            )

                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Xiaomi, Oppo, Vivo & Realme phones: allow auto-start and set battery to No restrictions in system settings.",
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            TaskyPrimaryButton(
                                text = "Send test reminder in 10 seconds",
                                onClick = {
                                    viewModel.scheduleTestReminderIn10Seconds()
                                    Toast.makeText(
                                        context,
                                        "Test reminder set for 10 seconds from now",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                icon = Icons.Filled.NotificationsActive,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("test_reminder_button")
                            )
                        }
                    }
                }
            }

            // App Updates (GitHub Releases Stable vs Beta Tester)
            TaskyStaggeredReveal(index = 6) {
                var updatesExpanded by remember { mutableStateOf(false) }
                val updatesArrowRotation by animateFloatAsState(
                    targetValue = if (updatesExpanded) 180f else 0f,
                    label = "updates_arrow_rotation"
                )
                val isCheckingUpdates = updateUiState is UpdateUiState.Checking

                TaskyCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { updatesExpanded = !updatesExpanded }
                            .padding(vertical = 4.dp)
                            .testTag("app_updates_dropdown_header"),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaskySectionHeader(
                            title = "App updates",
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TaskyStatusPill(
                                text = if (betaTesterEnabled) "Beta" else "Stable",
                                color = if (betaTesterEnabled) InfoBlue else accentColor
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = if (updatesExpanded) "Collapse app updates" else "Expand app updates",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(24.dp)
                                    .rotate(updatesArrowRotation)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = updatesExpanded,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(10.dp))
                            val lastCheckedText = remember(lastUpdateCheckTime) {
                                if (lastUpdateCheckTime > 0L) {
                                    "Last checked ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(lastUpdateCheckTime))}"
                                } else {
                                    "Not checked yet"
                                }
                            }
                            Text(
                                text = "Installed: v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE}) • $lastCheckedText",
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            // Beta tester toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    TaskyIconBadge(
                                        icon = Icons.Filled.Science,
                                        tint = InfoBlue,
                                        contentDescription = "Beta tester"
                                    )
                                    Column {
                                        Text("Beta tester", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "Get early pre-release builds from version_beta.json",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = taskyColors.textSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                TaskySwitch(
                                    checked = betaTesterEnabled,
                                    onCheckedChange = { viewModel.updateBetaTester(it) },
                                    accentColor = InfoBlue
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            HorizontalDivider(color = taskyColors.hairlineSoft)
                            Spacer(modifier = Modifier.height(12.dp))

                            // Background update notifications toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    TaskyIconBadge(
                                        icon = Icons.Filled.NotificationsActive,
                                        tint = accentColor,
                                        contentDescription = "Update alerts"
                                    )
                                    Column {
                                        Text("Background update alerts", style = MaterialTheme.typography.bodyLarge)
                                        Text(
                                            "Notify automatically when a new release is published",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = taskyColors.textSecondary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                TaskySwitch(
                                    checked = autoUpdateNotificationsEnabled,
                                    onCheckedChange = { viewModel.updateAutoUpdateNotifications(it) },
                                    accentColor = accentColor
                                )
                            }

                            when (val state = updateUiState) {
                                is UpdateUiState.UpToDate -> if (state.manual) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "You're on the latest ${if (state.checkedBeta) "Beta" else "Stable"} version (v${state.currentVersionName}).",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = taskyColors.winGreen
                                    )
                                }
                                is UpdateUiState.NotConfigured -> if (state.manual) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Set GITHUB_USER and REPO_NAME in AppUpdateModels.kt to connect your GitHub Releases feed.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = BrandAmber
                                    )
                                }
                                is UpdateUiState.Error -> if (state.manual) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = DangerCrimson
                                    )
                                }
                                else -> Unit
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            TaskyPrimaryButton(
                                text = if (isCheckingUpdates) "Checking GitHub..." else "Check for updates",
                                onClick = {
                                    if (!isCheckingUpdates) {
                                        viewModel.checkForUpdates(isManual = true, force = true)
                                    }
                                },
                                icon = Icons.Filled.SystemUpdate,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("check_updates_button")
                            )
                        }
                    }
                }
            }

            // Clear Reminder Logs (Danger)
            TaskyStaggeredReveal(index = 7) {
                TaskyCard(
                    onClick = { showClearHistoryDialog = true },
                    borderColor = DangerCrimson.copy(alpha = 0.45f)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            TaskyIconBadge(
                                icon = Icons.Filled.DeleteForever,
                                tint = DangerCrimson,
                                contentDescription = "Clear logs"
                            )
                            Column {
                                Text(
                                    text = "Clear reminder logs",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = DangerCrimson
                                )
                                Text(
                                    text = "Permanently delete complete and snooze log entries",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.textSecondary
                                )
                            }
                        }
                        Icon(
                            Icons.Filled.ChevronRight,
                            contentDescription = null,
                            tint = DangerCrimson
                        )
                    }
                }
            }

            if (showClearHistoryDialog) {
                AlertDialog(
                    onDismissRequest = { showClearHistoryDialog = false },
                    containerColor = taskyColors.cardElevated,
                    shape = RoundedCornerShape(28.dp),
                    title = { Text("Clear reminder logs?", style = MaterialTheme.typography.titleLarge) },
                    text = {
                        Text(
                            "This will permanently remove all recorded reminder history. Your active tasks will not be affected.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = taskyColors.textSecondary
                        )
                    },
                    confirmButton = {
                        TaskyDangerButton(
                            text = "Clear all",
                            onClick = {
                                viewModel.clearHistory()
                                showClearHistoryDialog = false
                                Toast.makeText(context, "History logs cleared", Toast.LENGTH_SHORT).show()
                            }
                        )
                    },
                    dismissButton = {
                        TaskyOutlinedButton(
                            text = "Cancel",
                            onClick = { showClearHistoryDialog = false }
                        )
                    }
                )
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ReminderHealthRow(
    label: String,
    subtitle: String,
    isHealthy: Boolean,
    accentColor: Color,
    onFixClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val taskyColors = LocalTaskyColors.current
    val statusColor = if (isHealthy) taskyColors.winGreen else DangerCrimson

    Row(
        modifier = modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onFixClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(statusColor.copy(alpha = 0.16f), shape = CircleShape)
                    .border(1.dp, statusColor.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isHealthy) Icons.Filled.Check else Icons.Filled.Close,
                    contentDescription = if (isHealthy) "Enabled" else "Needs attention",
                    tint = statusColor,
                    modifier = Modifier.size(16.dp)
                )
            }
            Column {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = taskyColors.textSecondary
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        TaskyStatusPill(
            text = if (isHealthy) "On" else "Fix",
            color = if (isHealthy) taskyColors.winGreen else accentColor,
            showPulseDot = !isHealthy,
            onClick = onFixClick
        )
    }
}
