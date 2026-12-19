package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.data.update.ApkDownloadResult
import com.example.data.update.AppUpdateChecker
import com.example.data.update.GitHubReleaseVersion
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.LocalTaskyColors
import com.example.ui.theme.PastelYellow
import com.example.ui.theme.TaskyDanger
import com.example.ui.theme.tnum
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import okhttp3.Call
import java.io.File
import java.util.Locale

private sealed class InAppDownloadState {
    data object Idle : InAppDownloadState()
    data class Downloading(
        val progressPercent: Int,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : InAppDownloadState()
    data class NeedsInstallPermission(val apkFile: File) : InAppDownloadState()
    data class ReadyToInstall(val apkFile: File) : InAppDownloadState()
    data class Error(val message: String) : InAppDownloadState()
}

private fun formatMegabytes(bytes: Long): String {
    val mb = bytes.coerceAtLeast(0L) / (1024f * 1024f)
    return String.format(Locale.US, "%.1f MB", mb)
}

@Composable
fun AppUpdateDialog(
    release: GitHubReleaseVersion,
    isBetaChannel: Boolean,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val taskyColors = LocalTaskyColors.current
    val accentColor = MaterialTheme.colorScheme.primary
    val onAccentColor = MaterialTheme.colorScheme.onPrimary
    val sheetBg = if (taskyColors.isDark) taskyColors.cardElevated else taskyColors.card
    val isBetaBadge = isBetaChannel || release.isPrerelease
    val channelColor = if (isBetaBadge) InfoBlue else accentColor

    val scope = rememberCoroutineScope()
    var downloadState by remember(release.apkUrl, release.latestVersionCode) {
        mutableStateOf<InAppDownloadState>(InAppDownloadState.Idle)
    }
    var knownFileSizeBytes by remember(release.apkUrl) { mutableStateOf(-1L) }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var activeCall by remember { mutableStateOf<Call?>(null) }
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }
    var waitingForInstallPermission by remember { mutableStateOf(false) }

    // Fetch APK size once for display before download starts
    LaunchedEffect(release.apkUrl) {
        if (release.apkUrl.isNotBlank()) {
            knownFileSizeBytes = AppUpdateChecker.fetchRemoteApkSizeBytes(release.apkUrl)
        }
    }

    // Smooth bottom-sheet entrance (fade + slide + slight scale)
    val entranceProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entranceProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
        )
    }
    val slidePx = with(density) { 42.dp.toPx() }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val apkFile = pendingInstallFile
        if (apkFile != null && waitingForInstallPermission) {
            waitingForInstallPermission = false
            if (AppUpdateChecker.canRequestPackageInstalls(context)) {
                downloadState = InAppDownloadState.ReadyToInstall(apkFile)
                AppUpdateChecker.launchApkInstall(context, apkFile)
            } else {
                downloadState = InAppDownloadState.NeedsInstallPermission(apkFile)
            }
        }
    }

    // Auto-continue install when returning via ON_RESUME after granting unknown-apps permission
    DisposableEffect(lifecycleOwner, pendingInstallFile, waitingForInstallPermission) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && waitingForInstallPermission) {
                val apkFile = pendingInstallFile
                if (apkFile != null && AppUpdateChecker.canRequestPackageInstalls(context)) {
                    waitingForInstallPermission = false
                    downloadState = InAppDownloadState.ReadyToInstall(apkFile)
                    AppUpdateChecker.launchApkInstall(context, apkFile)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun triggerInstallOrPermission(apkFile: File) {
        pendingInstallFile = apkFile
        if (AppUpdateChecker.canRequestPackageInstalls(context)) {
            waitingForInstallPermission = false
            downloadState = InAppDownloadState.ReadyToInstall(apkFile)
            AppUpdateChecker.launchApkInstall(context, apkFile)
        } else {
            waitingForInstallPermission = true
            downloadState = InAppDownloadState.NeedsInstallPermission(apkFile)
            runCatching {
                installPermissionLauncher.launch(AppUpdateChecker.createInstallUnknownAppsIntent(context))
            }.onFailure {
                waitingForInstallPermission = false
                downloadState = InAppDownloadState.Error(
                    "Unable to open 'Install unknown apps' settings. Please allow Tasky to install apps manually."
                )
            }
        }
    }

    fun cancelActiveDownload() {
        activeCall?.cancel()
        activeCall = null
        downloadJob?.cancel()
        downloadJob = null
    }

    fun startDownload() {
        if (downloadState is InAppDownloadState.Downloading) return
        cancelActiveDownload()
        downloadState = InAppDownloadState.Downloading(
            progressPercent = 0,
            downloadedBytes = 0L,
            totalBytes = knownFileSizeBytes
        )
        downloadJob = scope.launch {
            val result = AppUpdateChecker.downloadApk(
                context = context,
                rawApkUrl = release.apkUrl,
                onCallCreated = { call -> activeCall = call },
                onProgress = { percent, downloadedBytes, totalBytes ->
                    if (totalBytes > 0L) {
                        knownFileSizeBytes = totalBytes
                    }
                    if (downloadState is InAppDownloadState.Downloading) {
                        downloadState = InAppDownloadState.Downloading(
                            progressPercent = percent,
                            downloadedBytes = downloadedBytes,
                            totalBytes = totalBytes
                        )
                    }
                }
            )
            activeCall = null
            when (result) {
                is ApkDownloadResult.Success -> triggerInstallOrPermission(result.apkFile)
                is ApkDownloadResult.Cancelled -> downloadState = InAppDownloadState.Idle
                is ApkDownloadResult.Error -> downloadState = InAppDownloadState.Error(result.message)
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            cancelActiveDownload()
        }
    }

    val isDownloading = downloadState is InAppDownloadState.Downloading
    val canDismissOutside = !release.forceUpdate && !isDownloading

    Dialog(
        onDismissRequest = {
            if (!release.forceUpdate) {
                cancelActiveDownload()
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !release.forceUpdate,
            dismissOnClickOutside = canDismissOutside,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f * entranceProgress.value))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = canDismissOutside,
                    onClick = {
                        cancelActiveDownload()
                        onDismiss()
                    }
                ),
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                shape = RoundedCornerShape(32.dp),
                color = sheetBg,
                border = BorderStroke(
                    1.dp,
                    if (release.forceUpdate) TaskyDanger.copy(alpha = 0.55f) else taskyColors.divider
                ),
                shadowElevation = 20.dp,
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .graphicsLayer {
                        val p = entranceProgress.value
                        alpha = p
                        val scale = 0.96f + (0.04f * p)
                        scaleX = scale
                        scaleY = scale
                        translationY = slidePx * (1f - p)
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .testTag("app_update_dialog")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Drag handle
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(44.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(taskyColors.outline.copy(alpha = 0.65f))
                    )

                    // Header: 52dp accent circle + single-line title & pill badge + version line
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .background(
                                    if (isBetaBadge) InfoBlue.copy(alpha = 0.16f) else taskyColors.primaryTint,
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isBetaBadge) Icons.Rounded.NewReleases else Icons.Rounded.Download,
                                contentDescription = "App update available",
                                tint = channelColor,
                                modifier = Modifier.size(26.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Update available",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontSize = 21.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = taskyColors.ink,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = if (isBetaBadge) InfoBlue.copy(alpha = 0.16f) else taskyColors.primaryTint
                                ) {
                                    Text(
                                        text = if (isBetaBadge) "BETA" else "STABLE",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 10.sp,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = channelColor,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                    )
                                }
                            }

                            Text(
                                text = "v${BuildConfig.VERSION_NAME} → v${release.latestVersionName} · build ${release.latestVersionCode}",
                                style = MaterialTheme.typography.bodySmall.tnum(FontWeight.SemiBold),
                                color = taskyColors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // What's new scrollable changelog box
                    if (release.changelog.isNotBlank()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "What's new",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = taskyColors.ink
                            )
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = taskyColors.cardSubtle,
                                border = BorderStroke(1.dp, taskyColors.divider),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 180.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    val bullets = remember(release.changelog) {
                                        release.changelog
                                            .lines()
                                            .map { it.trim() }
                                            .filter { it.isNotEmpty() }
                                    }
                                    bullets.forEach { line ->
                                        val cleaned = line.removePrefix("•").removePrefix("-").removePrefix("*").trim()
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 7.dp)
                                                    .size(5.dp)
                                                    .background(accentColor, CircleShape)
                                            )
                                            Text(
                                                text = cleaned,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = taskyColors.inkSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Info chips row (file size + GitHub release)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (knownFileSizeBytes > 0L) {
                            Surface(
                                shape = CircleShape,
                                color = taskyColors.cardSubtle
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Storage,
                                        contentDescription = null,
                                        tint = taskyColors.muted,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = formatMegabytes(knownFileSizeBytes),
                                        style = MaterialTheme.typography.labelSmall.tnum(FontWeight.Bold),
                                        color = taskyColors.inkSecondary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = taskyColors.cardSubtle
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Verified,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "GitHub release",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = taskyColors.inkSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // Live Download / Install Status Area
                    when (val state = downloadState) {
                        is InAppDownloadState.Downloading -> {
                            val hasTotal = state.totalBytes > 0L
                            val targetFraction = if (hasTotal) {
                                (state.downloadedBytes.toFloat() / state.totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val animatedProgress by animateFloatAsState(
                                targetValue = targetFraction,
                                animationSpec = tween(durationMillis = 150),
                                label = "apk_download_progress"
                            )
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = taskyColors.cardSubtle,
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("update_download_progress_card")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (hasTotal) {
                                                "${formatMegabytes(state.downloadedBytes)} of ${formatMegabytes(state.totalBytes)} · ${state.progressPercent}%"
                                            } else {
                                                "Downloading · ${formatMegabytes(state.downloadedBytes)}"
                                            },
                                            style = MaterialTheme.typography.labelMedium.tnum(FontWeight.Bold),
                                            color = taskyColors.ink,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (hasTotal) {
                                        LinearProgressIndicator(
                                            progress = { animatedProgress },
                                            color = accentColor,
                                            trackColor = taskyColors.divider,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(CircleShape)
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            color = accentColor,
                                            trackColor = taskyColors.divider,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(CircleShape)
                                        )
                                    }
                                }
                            }
                        }

                        is InAppDownloadState.ReadyToInstall -> {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = taskyColors.winChipBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = "Download complete",
                                        tint = taskyColors.winGreen,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "Download complete. Ready to install.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = taskyColors.winGreen
                                    )
                                }
                            }
                        }

                        is InAppDownloadState.NeedsInstallPermission -> {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = PastelYellow.copy(alpha = if (taskyColors.isDark) 0.22f else 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Allow \"Install unknown apps\" for Tasky, then return here and installation will continue automatically.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (taskyColors.isDark) taskyColors.ink else Color(0xFF14131F),
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        is InAppDownloadState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = taskyColors.dangerBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ErrorOutline,
                                        contentDescription = "Download error",
                                        tint = taskyColors.dangerText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = state.message,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = taskyColors.dangerText
                                    )
                                }
                            }
                        }

                        InAppDownloadState.Idle -> Unit
                    }

                    if (release.forceUpdate && downloadState is InAppDownloadState.Idle) {
                        Text(
                            text = "This update includes critical fixes and is required to continue.",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                            color = taskyColors.dangerText
                        )
                    }

                    // Action Buttons (full-width 54dp pill primary + secondary Later text button)
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        when (val state = downloadState) {
                            is InAppDownloadState.Downloading -> {
                                TextButton(
                                    onClick = {
                                        cancelActiveDownload()
                                        downloadState = InAppDownloadState.Idle
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("update_cancel_button")
                                ) {
                                    Text(
                                        "Cancel",
                                        color = taskyColors.textSecondary,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }

                            is InAppDownloadState.ReadyToInstall -> {
                                Button(
                                    onClick = { triggerInstallOrPermission(state.apkFile) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = onAccentColor
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("update_install_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.InstallMobile,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "Install",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                if (!release.forceUpdate) {
                                    TextButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("update_later_button")
                                    ) {
                                        Text(
                                            "Later",
                                            color = taskyColors.textSecondary,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }

                            is InAppDownloadState.NeedsInstallPermission -> {
                                Button(
                                    onClick = { triggerInstallOrPermission(state.apkFile) },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = onAccentColor
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("update_grant_install_permission_button")
                                ) {
                                    Text(
                                        "Allow & install",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                if (!release.forceUpdate) {
                                    TextButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("update_later_button")
                                    ) {
                                        Text(
                                            "Later",
                                            color = taskyColors.textSecondary,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }

                            is InAppDownloadState.Error -> {
                                Button(
                                    onClick = { startDownload() },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = onAccentColor
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("update_retry_button")
                                ) {
                                    Text(
                                        "Retry download",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                if (!release.forceUpdate) {
                                    TextButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("update_later_button")
                                    ) {
                                        Text(
                                            "Later",
                                            color = taskyColors.textSecondary,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }

                            InAppDownloadState.Idle -> {
                                Button(
                                    onClick = { startDownload() },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accentColor,
                                        contentColor = onAccentColor
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                        .testTag("update_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        "Download & install",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                                if (!release.forceUpdate) {
                                    TextButton(
                                        onClick = onDismiss,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("update_later_button")
                                    ) {
                                        Text(
                                            "Later",
                                            color = taskyColors.textSecondary,
                                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
