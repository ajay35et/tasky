package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.backup.BackupManager
import com.example.data.backup.ExportBackupResult
import com.example.data.backup.ImportBackupResult
import com.example.data.preference.SettingsDataStore
import com.example.ui.TaskViewModel
import com.example.ui.UpdateUiState
import com.example.ui.components.checkReminderHealth
import com.example.ui.components.openBatteryOptimizationSettings
import com.example.ui.components.openExactAlarmSettings
import com.example.ui.components.openFullScreenIntentSettings
import com.example.ui.components.openNotificationSettings
import com.example.ui.components.openOverlaySettings
import com.example.ui.theme.*
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: TaskViewModel,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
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
    val settingsDataStore = remember(context) { SettingsDataStore(context.applicationContext) }
    val lastAutoBackupTimeMillis by settingsDataStore.lastAutoBackupTimeMillisFlow.collectAsState(initial = 0L)

    val accentColor = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val taskyColors = LocalTaskyColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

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
                coroutineScope.launch { snackbarHostState.showSnackbar(message) }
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
                coroutineScope.launch { snackbarHostState.showSnackbar(message) }
            }
        }
    }

    var showEditNameDialog by remember { mutableStateOf(false) }
    var editNameValue by remember(username) { mutableStateOf(username) }
    var showFirstDayDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val initials = remember(username) {
        val clean = username.trim()
        if (clean.isEmpty()) "TY"
        else {
            val words = clean.split(" ").filter { it.isNotBlank() }
            if (words.size > 1) "${words[0].take(1)}${words[1].take(1)}".uppercase() else clean.take(2).uppercase()
        }
    }

    Scaffold(
        containerColor = taskyColors.screenBg,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Top bar: back circle, centered Settings title
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TaskyIconCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onNavigateBack
                )
                Text(
                    text = "Settings",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = taskyColors.ink
                )
                Spacer(modifier = Modifier.size(48.dp))
            }

            // Profile Card (accent-colored 28dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(accentColor, RoundedCornerShape(28.dp))
                    .clickable {
                        editNameValue = username
                        showEditNameDialog = true
                    }
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(PastelYellow, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = initials,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = PastelInk
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = username.ifBlank { "Tasky User" },
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = onAccent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Display name · tap to edit",
                        style = MaterialTheme.typography.bodySmall,
                        color = onAccent.copy(alpha = 0.82f)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(Color.White.copy(alpha = 0.22f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "Edit display name",
                        tint = onAccent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            // APPEARANCE
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskySectionLabel("Appearance")
                TaskyCard(contentPadding = PaddingValues(16.dp)) {
                    // Segmented control: Light / Dark / System
                    val modes = listOf("LIGHT" to "Light", "DARK" to "Dark", "SYSTEM" to "System")
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(taskyColors.cardSubtle, CircleShape)
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        modes.forEach { (key, label) ->
                            val selected = currentTheme.equals(key, ignoreCase = true) ||
                                (key == "DARK" && currentTheme.equals("AMOLED", ignoreCase = true))
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) taskyColors.ink else Color.Transparent, CircleShape)
                                    .clickable { viewModel.updateTheme(key) },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                                    color = if (selected) taskyColors.screenBg else taskyColors.muted,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Accent colour",
                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp),
                        color = taskyColors.ink
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaskyAccentPresets.forEach { (hex, name) ->
                            val swatchColor = try {
                                Color(android.graphics.Color.parseColor(hex))
                            } catch (_: Exception) {
                                TaskyPurple
                            }
                            val selected = accentHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .clickable { viewModel.updateAccentColor(hex) },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .border(
                                            width = if (selected) 2.5.dp else 0.dp,
                                            color = if (selected) taskyColors.ink else Color.Transparent,
                                            shape = CircleShape
                                        )
                                        .padding(if (selected) 3.dp else 0.dp)
                                        .background(swatchColor, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "$name selected",
                                            tint = if (swatchColor.luminance() > 0.45f) TaskyInkLight else Color.White,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // PREFERENCES
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskySectionLabel("Preferences")
                TaskyCard(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)) {
                    SettingsToggleRow(
                        title = "Vibrate on alerts",
                        checked = vibrationEnabled,
                        onCheckedChange = { viewModel.updateVibration(it) }
                    )
                    HorizontalDivider(color = taskyColors.divider)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showFirstDayDialog = true }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "First day of week",
                            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                            color = taskyColors.ink
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (firstDayPref == 2) "Monday" else "Sunday",
                                style = MaterialTheme.typography.bodyMedium,
                                color = taskyColors.muted
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = "Change first day of week",
                                tint = taskyColors.muted
                            )
                        }
                    }
                    HorizontalDivider(color = taskyColors.divider)
                    SettingsToggleRow(
                        title = "Security PIN lock",
                        checked = isBiometricEnabled,
                        onCheckedChange = { viewModel.updateBiometricLock(it) }
                    )
                }
            }

            // BACKUP & STORAGE
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskySectionLabel("Backup & storage")
                TaskyCard(contentPadding = PaddingValues(16.dp)) {
                    Text(
                        text = "Export an encrypted .tasky snapshot of your tasks, categories, reminders, and preferences, or merge-import an existing backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = taskyColors.muted
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TaskyPrimaryButton(
                            text = "Export backup",
                            enabled = !backupInProgress,
                            containerColor = taskyColors.ink,
                            contentColor = taskyColors.screenBg,
                            onClick = {
                                exportBackupLauncher.launch(BackupManager.generateBackupFileName())
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_backup_button")
                        )
                        TaskyOutlineButton(
                            text = "Merge import",
                            enabled = !backupInProgress,
                            onClick = { importBackupLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("import_backup_button")
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = taskyColors.divider)
                    Spacer(modifier = Modifier.height(12.dp))

                    val autoBackupFile = remember(context, lastAutoBackupTimeMillis) {
                        BackupManager.getAutoBackupFile(context)
                    }
                    val autoBackupExists = autoBackupFile.exists()
                    val lastAutoBackupLabel = remember(lastAutoBackupTimeMillis, autoBackupExists) {
                        if (lastAutoBackupTimeMillis <= 0L || !autoBackupExists) {
                            "Last auto-backup: Not created yet"
                        } else {
                            val daysAgo = ((System.currentTimeMillis() - lastAutoBackupTimeMillis) /
                                (24L * 60 * 60 * 1000L)).coerceAtLeast(0L)
                            val dateStr = DateFormat.getDateInstance(DateFormat.MEDIUM)
                                .format(Date(lastAutoBackupTimeMillis))
                            val agoLabel = when (daysAgo) {
                                0L -> "Today"
                                1L -> "1 day ago"
                                else -> "$daysAgo days ago"
                            }
                            "Last auto-backup: $dateStr ($agoLabel)"
                        }
                    }

                    Text(
                        text = lastAutoBackupLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = taskyColors.muted,
                        modifier = Modifier.testTag("auto_backup_status_text")
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    TaskyOutlineButton(
                        text = "Restore Auto-Backup",
                        enabled = !backupInProgress && autoBackupExists,
                        onClick = {
                            val file = BackupManager.getAutoBackupFile(context)
                            if (!file.exists()) {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("No auto-backup file found.")
                                }
                            } else {
                                viewModel.importEncryptedBackup(Uri.fromFile(file)) { result ->
                                    val message = when (result) {
                                        is ImportBackupResult.Success -> {
                                            val taskNoun = if (result.importedTaskCount == 1) "task" else "tasks"
                                            val dupNoun = if (result.skippedDuplicateTaskCount == 1) "duplicate" else "duplicates"
                                            "Restored ${result.importedTaskCount} new $taskNoun (${result.skippedDuplicateTaskCount} $dupNoun skipped)"
                                        }
                                        is ImportBackupResult.Error -> result.message
                                    }
                                    coroutineScope.launch { snackbarHostState.showSnackbar(message) }
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("restore_auto_backup_button")
                    )
                }
            }

            // PERMISSIONS
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TaskySectionLabel("Permissions")
                TaskyCard(contentPadding = PaddingValues(16.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PermissionStatusChip("Notifications", health.notificationsEnabled) {
                            openNotificationSettings(context)
                        }
                        PermissionStatusChip("Exact alarms", health.exactAlarmsAllowed) {
                            openExactAlarmSettings(context)
                        }
                        PermissionStatusChip("Display over apps", health.overlayAllowed) {
                            openOverlaySettings(context)
                        }
                        PermissionStatusChip("Full-screen alerts", health.fullScreenIntentAllowed) {
                            openFullScreenIntentSettings(context)
                        }
                        PermissionStatusChip("Battery unrestricted", health.batteryOptimizationOff) {
                            openBatteryOptimizationSettings(context)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    TaskyOutlineButton(
                        text = "Send test reminder in 10 seconds",
                        onClick = {
                            if (!viewModel.appActive.value) {
                                Toast.makeText(
                                    context,
                                    "Tasky is inactive",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else if (viewModel.notificationsMuted.value) {
                                Toast.makeText(
                                    context,
                                    "Reminders are muted",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                viewModel.scheduleTestReminderIn10Seconds()
                                Toast.makeText(
                                    context,
                                    "Test reminder set for 10 seconds from now",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_reminder_button")
                    )

                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Xiaomi, Oppo, Vivo & Realme phones: allow auto-start and set battery to No restrictions in system settings.",
                        style = MaterialTheme.typography.bodySmall,
                        color = taskyColors.muted
                    )
                }
            }

            // APP UPDATES
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isCheckingUpdates = updateUiState is UpdateUiState.Checking
                val lastCheckedStr = remember(lastUpdateCheckTime) {
                    if (lastUpdateCheckTime > 0L) {
                        val diffMin = ((System.currentTimeMillis() - lastUpdateCheckTime) / 60_000L).coerceAtLeast(0L)
                        when {
                            diffMin < 1L -> "checked just now"
                            diffMin < 60L -> "checked $diffMin min ago"
                            else -> "checked ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(lastUpdateCheckTime))}"
                        }
                    } else {
                        "not checked yet"
                    }
                }

                TaskySectionLabel("App updates")
                TaskyCard(contentPadding = PaddingValues(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .background(taskyColors.primaryTint, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SystemUpdate,
                                contentDescription = "Installed version",
                                tint = accentColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Installed v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = taskyColors.ink
                            )
                            Text(
                                text = "Build ${BuildConfig.VERSION_CODE} · $lastCheckedStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.muted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    HorizontalDivider(color = taskyColors.divider)

                    SettingsToggleRow(
                        title = "Beta tester",
                        checked = betaTesterEnabled,
                        onCheckedChange = { viewModel.updateBetaTester(it) },
                        accentColor = InfoBlue
                    )
                    HorizontalDivider(color = taskyColors.divider)
                    SettingsToggleRow(
                        title = "Background update alerts",
                        checked = autoUpdateNotificationsEnabled,
                        onCheckedChange = { viewModel.updateAutoUpdateNotifications(it) }
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    TaskyPrimaryButton(
                        text = if (isCheckingUpdates) "Checking..." else "Check for updates",
                        icon = if (isCheckingUpdates) null else Icons.Rounded.Refresh,
                        enabled = !isCheckingUpdates,
                        onClick = { viewModel.checkForUpdates(isManual = true, force = true) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("check_updates_button")
                    )

                    Spacer(modifier = Modifier.height(10.dp))

                    when (val state = updateUiState) {
                        is UpdateUiState.Checking -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = accentColor
                                )
                                Text(
                                    text = "Checking GitHub Releases...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = taskyColors.muted
                                )
                            }
                        }
                        is UpdateUiState.UpToDate -> if (state.manual) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = taskyColors.winGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "You're on the latest ${if (state.checkedBeta) "Beta" else "Stable"} version.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = taskyColors.winGreen
                                )
                            }
                        }
                        is UpdateUiState.Error -> if (state.manual) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.dangerText
                            )
                        }
                        is UpdateUiState.NotConfigured -> if (state.manual) {
                            Text(
                                text = "Configure GITHUB_USER and REPO_NAME in AppUpdateModels.kt.",
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.dangerText
                            )
                        }
                        else -> Unit
                    }
                }
            }

            // Danger: Clear reminder logs
            Surface(
                onClick = { showClearHistoryDialog = true },
                shape = RoundedCornerShape(22.dp),
                color = taskyColors.dangerBg,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = taskyColors.dangerText,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Clear reminder logs",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = taskyColors.dangerText,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = taskyColors.dangerText
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = taskyColors.card,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Display name", style = MaterialTheme.typography.titleLarge, color = taskyColors.ink) },
            text = {
                OutlinedTextField(
                    value = editNameValue,
                    onValueChange = { editNameValue = it },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = taskyTextFieldColors(accentColor),
                    placeholder = { Text("Enter your name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TaskyPrimaryButton(
                    text = "Save",
                    onClick = {
                        viewModel.updateUsername(editNameValue.trim().ifEmpty { "Ajay" })
                        showEditNameDialog = false
                    }
                )
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text("Cancel", color = taskyColors.muted)
                }
            }
        )
    }

    if (showFirstDayDialog) {
        AlertDialog(
            onDismissRequest = { showFirstDayDialog = false },
            containerColor = taskyColors.card,
            shape = RoundedCornerShape(28.dp),
            title = { Text("First day of week", style = MaterialTheme.typography.titleLarge, color = taskyColors.ink) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2 to "Monday", 1 to "Sunday").forEach { (value, label) ->
                        val selected = firstDayPref == value
                        Surface(
                            onClick = {
                                viewModel.updateFirstDayOfWeek(value)
                                showFirstDayDialog = false
                            },
                            shape = RoundedCornerShape(18.dp),
                            color = if (selected) taskyColors.primaryTint else taskyColors.cardSubtle,
                            border = BorderStroke(1.dp, if (selected) accentColor else Color.Transparent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(label, style = MaterialTheme.typography.titleMedium, color = taskyColors.ink)
                                if (selected) {
                                    Icon(Icons.Rounded.Check, contentDescription = "Selected", tint = accentColor)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFirstDayDialog = false }) {
                    Text("Close", color = taskyColors.muted)
                }
            }
        )
    }

    if (showClearHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showClearHistoryDialog = false },
            containerColor = taskyColors.card,
            shape = RoundedCornerShape(28.dp),
            title = { Text("Clear reminder logs?", style = MaterialTheme.typography.titleLarge, color = taskyColors.ink) },
            text = {
                Text(
                    "This will permanently remove all recorded reminder history. Your active tasks will not be affected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = taskyColors.muted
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
                TaskyOutlineButton(
                    text = "Cancel",
                    onClick = { showClearHistoryDialog = false }
                )
            }
        )
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val taskyColors = LocalTaskyColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
            color = taskyColors.ink
        )
        TaskyToggle(
            checked = checked,
            onCheckedChange = onCheckedChange,
            accentColor = accentColor
        )
    }
}

@Composable
private fun PermissionStatusChip(
    label: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    TaskyChip(
        label = label,
        containerColor = if (granted) taskyColors.winChipBg else taskyColors.dangerBg,
        contentColor = if (granted) taskyColors.winGreen else taskyColors.dangerText,
        showDot = true,
        dotColor = if (granted) taskyColors.winGreen else taskyColors.danger,
        onClick = onClick
    )
}
