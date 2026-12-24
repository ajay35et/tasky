package com.example

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.example.data.backup.BackupManager
import com.example.data.local.AppDatabase
import com.example.data.preference.AppActiveStorage
import com.example.data.preference.SettingsDataStore
import com.example.data.repository.TaskRepository
import com.example.data.update.AppUpdateNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import com.example.data.update.GitHubReleaseVersion
import com.example.ui.TaskFlowNavHost
import com.example.ui.TaskViewModel
import com.example.ui.TaskViewModelFactory
import com.example.ui.UpdateUiState
import com.example.ui.components.AppUpdateDialog
import com.example.ui.components.openBatteryOptimizationSettings
import com.example.ui.components.openExactAlarmSettings
import com.example.ui.components.openNotificationSettings
import com.example.ui.components.openOverlaySettings
import com.example.ui.legacy.LegacyTaskFlowNavHost
import com.example.ui.theme.LocalTaskyColors
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.TaskyInactiveDialog
import com.example.util.AppLifecycleController

private const val USE_LEGACY_UI = false

data class StartupPermissionState(
    val notificationsGranted: Boolean = false,
    val exactAlarmsGranted: Boolean = false,
    val overlayGranted: Boolean = false,
    val batteryExemptionGranted: Boolean = false
) {
    val allGranted: Boolean
        get() = notificationsGranted && exactAlarmsGranted && overlayGranted && batteryExemptionGranted

    val grantedCount: Int
        get() = listOf(
            notificationsGranted,
            exactAlarmsGranted,
            overlayGranted,
            batteryExemptionGranted
        ).count { it }
}

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: TaskViewModel

    private var permissionState by mutableStateOf(StartupPermissionState())
    private var splashFinished by mutableStateOf(false)
    private var showStartupPermissionDialog by mutableStateOf(false)
    private var permissionDialogDismissedThisSession by mutableStateOf(false)
    private var inactiveDialogDismissedThisSession by mutableStateOf(false)
    private var suppressInactiveDialogForLaunch by mutableStateOf(false)
    private var notificationPromptAttempted by mutableStateOf(false)
    private var openedFromUpdateNotification by mutableStateOf(false)
    private var pendingNotificationRelease by mutableStateOf<Pair<GitHubReleaseVersion, Boolean>?>(null)
    private var isFirstResume = true

    private val requestNotificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        notificationPromptAttempted = true
        refreshPermissionStates()
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            )
            if (!canShowRationale) {
                openNotificationSettings(this)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        val splashStartUptime = SystemClock.uptimeMillis()
        var firstComposeFrameReady = false
        splashScreen.setKeepOnScreenCondition {
            !firstComposeFrameReady && (SystemClock.uptimeMillis() - splashStartUptime) < 300L
        }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val database = AppDatabase.getDatabase(applicationContext, lifecycleScope)
        val settingsDataStore = SettingsDataStore(applicationContext)
        val repository = TaskRepository(
            taskDao = database.taskDao(),
            categoryDao = database.categoryDao(),
            reminderHistoryDao = database.reminderHistoryDao()
        )

        val factory = TaskViewModelFactory(repository, settingsDataStore, applicationContext)
        viewModel = ViewModelProvider(this, factory)[TaskViewModel::class.java]

        openedFromUpdateNotification = intent?.getBooleanExtra(
            AppUpdateNotificationHelper.EXTRA_OPEN_UPDATE_CHECK,
            false
        ) == true
        pendingNotificationRelease = AppUpdateNotificationHelper.extractReleaseFromIntent(intent)

        viewModel.syncUpdateSchedule()
        suppressInactiveDialogForLaunch = AppActiveStorage.consumeSuppressInactiveDialogOnce(applicationContext)
        AppLifecycleController.publishDynamicShortcut(applicationContext, viewModel.appActive.value)
        refreshPermissionStates()

        lifecycleScope.launch(Dispatchers.IO) {
            cleanupOldUpdateApks()
            try {
                BackupManager.createRollingAutoBackupIfDue(
                    context = applicationContext,
                    database = database,
                    settingsDataStore = settingsDataStore
                )
            } catch (_: Exception) {
            }
        }

        setContent {
            val appTheme by viewModel.theme.collectAsState()
            val accentHex by viewModel.accentColor.collectAsState()
            val updateUiState by viewModel.updateUiState.collectAsState()
            val appActive by viewModel.appActive.collectAsState()

            LaunchedEffect(Unit) {
                firstComposeFrameReady = true
                val notifRelease = pendingNotificationRelease
                if (notifRelease != null) {
                    viewModel.showUpdateFromNotification(notifRelease.first, notifRelease.second)
                    pendingNotificationRelease = null
                }
                val fromNotif = openedFromUpdateNotification
                if (fromNotif) {
                    openedFromUpdateNotification = false
                }
                viewModel.checkForUpdates(
                    isManual = fromNotif,
                    force = true
                )
            }

            LaunchedEffect(openedFromUpdateNotification, pendingNotificationRelease) {
                val notifRelease = pendingNotificationRelease
                if (notifRelease != null) {
                    viewModel.showUpdateFromNotification(notifRelease.first, notifRelease.second)
                    pendingNotificationRelease = null
                }
                if (openedFromUpdateNotification) {
                    openedFromUpdateNotification = false
                    if (viewModel.availableUpdate.value != null) {
                        viewModel.reopenUpdateDialog()
                    } else {
                        viewModel.checkForUpdates(isManual = true, force = true)
                    }
                }
            }

            MyApplicationTheme(
                theme = appTheme,
                customAccentColor = accentHex
            ) {
                if (USE_LEGACY_UI) {
                    LegacyTaskFlowNavHost(
                        viewModel = viewModel,
                        onSplashFinished = {
                            splashFinished = true
                            refreshPermissionStates()
                            if (!permissionState.allGranted && !permissionDialogDismissedThisSession) {
                                showStartupPermissionDialog = true
                            }
                        }
                    )
                } else {
                    TaskFlowNavHost(
                        viewModel = viewModel,
                        onSplashFinished = {
                            splashFinished = true
                            refreshPermissionStates()
                            if (!permissionState.allGranted && !permissionDialogDismissedThisSession) {
                                showStartupPermissionDialog = true
                            }
                        }
                    )
                }

                val showPermissionNow = splashFinished && showStartupPermissionDialog
                val showInactiveNow = splashFinished &&
                    !showPermissionNow &&
                    !appActive &&
                    !inactiveDialogDismissedThisSession &&
                    !suppressInactiveDialogForLaunch

                if (showPermissionNow) {
                    StartupPermissionsDialog(
                        state = permissionState,
                        onRequestNotifications = { requestNotificationsPermission() },
                        onRequestExactAlarms = { requestExactAlarmPermission() },
                        onRequestOverlay = { requestOverlayPermission() },
                        onRequestBatteryExemption = { requestBatteryOptimizationExemption() },
                        onDismiss = {
                            permissionDialogDismissedThisSession = true
                            showStartupPermissionDialog = false
                        }
                    )
                } else if (showInactiveNow) {
                    TaskyInactiveDialog(
                        onActivate = {
                            inactiveDialogDismissedThisSession = false
                            viewModel.activateApp {
                                runOnUiThread {
                                    Toast.makeText(
                                        applicationContext,
                                        "Tasky is active - reminders synced",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onLater = {
                            inactiveDialogDismissedThisSession = true
                        }
                    )
                }

                val availableState = updateUiState as? UpdateUiState.Available
                if (splashFinished && availableState != null && !showPermissionNow && !showInactiveNow) {
                    AppUpdateDialog(
                        release = availableState.release,
                        isBetaChannel = availableState.isBetaChannel,
                        onDismiss = { viewModel.dismissUpdateDialog() }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val extracted = AppUpdateNotificationHelper.extractReleaseFromIntent(intent)
        if (extracted != null) {
            pendingNotificationRelease = extracted
        }
        if (intent.getBooleanExtra(AppUpdateNotificationHelper.EXTRA_OPEN_UPDATE_CHECK, false)) {
            openedFromUpdateNotification = true
        }
    }

    override fun onStop() {
        super.onStop()
        // Reset session dismissal so returning from background prompts again while Tasky is inactive
        inactiveDialogDismissedThisSession = false
        suppressInactiveDialogForLaunch = false
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStates()
        if (::viewModel.isInitialized) {
            if (AppActiveStorage.consumeSuppressInactiveDialogOnce(applicationContext)) {
                suppressInactiveDialogForLaunch = true
            }
            viewModel.refreshAppActiveFromStorage()
        }
        if (isFirstResume) {
            isFirstResume = false
        } else if (::viewModel.isInitialized) {
            // Re-check when returning to foreground (throttled to ~10 minutes inside ViewModel)
            viewModel.checkForUpdates(isManual = false, force = false)
        }
    }

    private fun refreshPermissionStates() {
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED &&
                NotificationManagerCompat.from(this).areNotificationsEnabled()
        } else {
            NotificationManagerCompat.from(this).areNotificationsEnabled()
        }

        val alarmManager = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exactAlarmsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val overlayGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }

        val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        val batteryExemptionGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            powerManager.isIgnoringBatteryOptimizations(packageName)
        } else {
            true
        }

        permissionState = StartupPermissionState(
            notificationsGranted = notificationsGranted,
            exactAlarmsGranted = exactAlarmsGranted,
            overlayGranted = overlayGranted,
            batteryExemptionGranted = batteryExemptionGranted
        )
    }

    private fun requestNotificationsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val runtimeGranted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!runtimeGranted) {
                val canShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                )
                if (!notificationPromptAttempted || canShowRationale) {
                    requestNotificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    openNotificationSettings(this)
                }
            } else {
                openNotificationSettings(this)
            }
        } else {
            openNotificationSettings(this)
        }
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            } catch (_: Exception) {
                openExactAlarmSettings(this)
            }
        } else {
            openExactAlarmSettings(this)
        }
    }

    private fun requestOverlayPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            } catch (_: Exception) {
                openOverlaySettings(this)
            }
        } else {
            openOverlaySettings(this)
        }
    }

    private fun requestBatteryOptimizationExemption() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            } catch (_: Exception) {
                openBatteryOptimizationSettings(this)
            }
        } else {
            openBatteryOptimizationSettings(this)
        }
    }

    private fun cleanupOldUpdateApks() {
        val candidates = listOfNotNull(
            File(cacheDir, "updates/tasky-update.apk"),
            getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)?.let { File(it, "tasky-update.apk") }
        )
        for (apkFile in candidates) {
            try {
                if (apkFile.exists()) {
                    apkFile.delete()
                }
            } catch (_: Exception) {
            }
        }
    }
}

private data class PermissionStepItem(
    val stepNumber: Int,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val isGranted: Boolean,
    val onGrantClick: () -> Unit
)

@Composable
private fun StartupPermissionsDialog(
    state: StartupPermissionState,
    onRequestNotifications: () -> Unit,
    onRequestExactAlarms: () -> Unit,
    onRequestOverlay: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onDismiss: () -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    val accentColor = MaterialTheme.colorScheme.primary

    val steps = listOf(
        PermissionStepItem(
            stepNumber = 1,
            title = "Notifications",
            subtitle = "Deliver task reminders and sound alerts",
            icon = Icons.Filled.NotificationsActive,
            isGranted = state.notificationsGranted,
            onGrantClick = onRequestNotifications
        ),
        PermissionStepItem(
            stepNumber = 2,
            title = "Exact Alarms",
            subtitle = "Fire reminders at the exact scheduled minute",
            icon = Icons.Filled.Alarm,
            isGranted = state.exactAlarmsGranted,
            onGrantClick = onRequestExactAlarms
        ),
        PermissionStepItem(
            stepNumber = 3,
            title = "Display Over Other Apps",
            subtitle = "Show floating & full-screen reminder popups",
            icon = Icons.Filled.Layers,
            isGranted = state.overlayGranted,
            onGrantClick = onRequestOverlay
        ),
        PermissionStepItem(
            stepNumber = 4,
            title = "Battery Optimization",
            subtitle = "Keep alarms active when the phone is idle",
            icon = Icons.Filled.BatteryChargingFull,
            isGranted = state.batteryExemptionGranted,
            onGrantClick = onRequestBatteryExemption
        )
    )

    val nextPendingStep = steps.firstOrNull { !it.isGranted }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (taskyColors.isDark) taskyColors.cardElevated else taskyColors.card,
        shape = RoundedCornerShape(32.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Required permissions",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                        color = taskyColors.ink
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (state.allGranted) taskyColors.winChipBg else taskyColors.primaryTint
                    ) {
                        Text(
                            text = "${state.grantedCount}/4",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                            color = if (state.allGranted) taskyColors.winGreen else accentColor,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = if (state.allGranted) {
                        "All permissions are active. Your reminders will fire reliably."
                    } else {
                        "Complete each step below so reminders and overlays never get skipped."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = taskyColors.textSecondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                steps.forEach { step ->
                    val isNextActive = nextPendingStep?.stepNumber == step.stepNumber
                    val rowBorder = when {
                        step.isGranted -> taskyColors.winGreen.copy(alpha = 0.35f)
                        isNextActive -> accentColor.copy(alpha = 0.65f)
                        else -> taskyColors.divider
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(20.dp))
                            .background(taskyColors.cardSubtle, RoundedCornerShape(20.dp))
                            .border(1.dp, rowBorder, RoundedCornerShape(20.dp))
                            .clickable(enabled = !step.isGranted, onClick = step.onGrantClick)
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                            .testTag("startup_permission_step_${step.stepNumber}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(
                                    color = if (step.isGranted) taskyColors.winChipBg else taskyColors.primaryTint,
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = step.icon,
                                contentDescription = step.title,
                                tint = if (step.isGranted) taskyColors.winGreen else accentColor,
                                modifier = Modifier.size(19.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${step.stepNumber}. ${step.title}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = taskyColors.ink
                            )
                            Text(
                                text = step.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = taskyColors.textSecondary
                            )
                        }

                        PermissionStatusChip(isGranted = step.isGranted)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (nextPendingStep != null) {
                        nextPendingStep.onGrantClick()
                    } else {
                        onDismiss()
                    }
                },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (state.allGranted) taskyColors.winGreen else accentColor,
                    contentColor = if (state.allGranted) Color.White else MaterialTheme.colorScheme.onPrimary
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("startup_permission_primary_button")
            ) {
                Text(
                    text = if (nextPendingStep != null) {
                        "Grant ${nextPendingStep.title}"
                    } else {
                        "All set! Continue"
                    },
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            if (!state.allGranted) {
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("startup_permission_later_button")
                ) {
                    Text(
                        "Later",
                        color = taskyColors.textSecondary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    )
}

@Composable
private fun PermissionStatusChip(isGranted: Boolean) {
    val taskyColors = LocalTaskyColors.current
    val bgColor = if (isGranted) {
        taskyColors.winChipBg
    } else {
        PastelYellow.copy(alpha = if (taskyColors.isDark) 0.22f else 0.6f)
    }
    val textColor = if (isGranted) {
        taskyColors.winGreen
    } else if (taskyColors.isDark) {
        PastelYellow
    } else {
        Color(0xFF14131F)
    }

    Row(
        modifier = Modifier
            .background(bgColor, CircleShape)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = if (isGranted) Icons.Filled.CheckCircle else Icons.Filled.Schedule,
            contentDescription = if (isGranted) "Granted" else "Pending",
            tint = textColor,
            modifier = Modifier.size(12.dp)
        )
        Text(
            text = if (isGranted) "Granted" else "Pending",
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
            color = textColor,
            maxLines = 1
        )
    }
}
