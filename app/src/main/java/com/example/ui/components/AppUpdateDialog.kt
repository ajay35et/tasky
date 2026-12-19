package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.update.ApkDownloadResult
import com.example.data.update.AppUpdateChecker
import com.example.data.update.GitHubReleaseVersion
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.LocalTaskyColors
import com.example.ui.theme.OnGoldDark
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
    val taskyColors = LocalTaskyColors.current
    val accentColor = MaterialTheme.colorScheme.primary
    val containerColor = if (taskyColors.isDark) taskyColors.cardElevated else MaterialTheme.colorScheme.surface
    val cardSubtleBg = if (taskyColors.isDark) taskyColors.cardSubtle else MaterialTheme.colorScheme.surfaceVariant
    val isBetaBadge = isBetaChannel || release.isPrerelease

    val scope = rememberCoroutineScope()
    var downloadState by remember(release.apkUrl, release.latestVersionCode) {
        mutableStateOf<InAppDownloadState>(InAppDownloadState.Idle)
    }
    var downloadJob by remember { mutableStateOf<Job?>(null) }
    var activeCall by remember { mutableStateOf<Call?>(null) }
    var pendingInstallFile by remember { mutableStateOf<File?>(null) }

    val installPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        val apkFile = pendingInstallFile
        if (apkFile != null) {
            if (AppUpdateChecker.canRequestPackageInstalls(context)) {
                downloadState = InAppDownloadState.ReadyToInstall(apkFile)
                AppUpdateChecker.launchApkInstall(context, apkFile)
            } else {
                downloadState = InAppDownloadState.NeedsInstallPermission(apkFile)
            }
        }
    }

    fun triggerInstallOrPermission(apkFile: File) {
        pendingInstallFile = apkFile
        if (AppUpdateChecker.canRequestPackageInstalls(context)) {
            downloadState = InAppDownloadState.ReadyToInstall(apkFile)
            AppUpdateChecker.launchApkInstall(context, apkFile)
        } else {
            downloadState = InAppDownloadState.NeedsInstallPermission(apkFile)
            runCatching {
                installPermissionLauncher.launch(AppUpdateChecker.createInstallUnknownAppsIntent(context))
            }.onFailure {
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
            totalBytes = -1L
        )
        downloadJob = scope.launch {
            val result = AppUpdateChecker.downloadApk(
                context = context,
                rawApkUrl = release.apkUrl,
                onCallCreated = { call -> activeCall = call },
                onProgress = { percent, downloadedBytes, totalBytes ->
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

    Dialog(
        onDismissRequest = {
            if (!release.forceUpdate) {
                cancelActiveDownload()
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !release.forceUpdate,
            dismissOnClickOutside = !release.forceUpdate && !isDownloading
        )
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = containerColor,
            border = BorderStroke(
                1.5.dp,
                if (release.forceUpdate) DangerCrimson.copy(alpha = 0.8f) else accentColor.copy(alpha = 0.7f)
            ),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_update_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .background(accentColor.copy(alpha = 0.16f), CircleShape)
                            .border(1.dp, accentColor.copy(alpha = 0.5f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isBetaBadge) Icons.Filled.NewReleases else Icons.Filled.SystemUpdate,
                            contentDescription = "App update available",
                            tint = accentColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Update available",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (isBetaBadge) InfoBlue.copy(alpha = 0.18f) else accentColor.copy(alpha = 0.18f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isBetaBadge) InfoBlue.copy(alpha = 0.5f) else accentColor.copy(alpha = 0.5f)
                                )
                            ) {
                                Text(
                                    text = if (isBetaBadge) "BETA" else "STABLE",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isBetaBadge) InfoBlue else accentColor,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} → v${release.latestVersionName} (build ${release.latestVersionCode})",
                            style = MaterialTheme.typography.bodySmall,
                            color = taskyColors.textSecondary
                        )
                    }
                }

                // Changelog
                if (release.changelog.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cardSubtleBg,
                        border = BorderStroke(1.dp, taskyColors.hairlineSoft),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 180.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "What's new",
                                style = MaterialTheme.typography.labelMedium,
                                color = accentColor
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = release.changelog.trim(),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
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
                            label = "apk_download_progress"
                        )
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = cardSubtleBg,
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_download_progress_card")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (hasTotal) "Downloading... ${state.progressPercent}%" else "Downloading update...",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (hasTotal) {
                                            "${formatMegabytes(state.downloadedBytes)} / ${formatMegabytes(state.totalBytes)}"
                                        } else {
                                            formatMegabytes(state.downloadedBytes)
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = taskyColors.textSecondary
                                    )
                                }
                                if (hasTotal) {
                                    LinearProgressIndicator(
                                        progress = { animatedProgress },
                                        color = accentColor,
                                        trackColor = taskyColors.hairlineSoft,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(CircleShape)
                                    )
                                } else {
                                    LinearProgressIndicator(
                                        color = accentColor,
                                        trackColor = taskyColors.hairlineSoft,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(CircleShape)
                                    )
                                }
                            }
                        }
                    }

                    is InAppDownloadState.ReadyToInstall -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = accentColor.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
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
                                    tint = accentColor,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Download complete (100%). Ready to install.",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    is InAppDownloadState.NeedsInstallPermission -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = BrandAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, BrandAmber.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Allow \"Install unknown apps\" for Tasky to install this update automatically.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    is InAppDownloadState.Error -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = DangerCrimson.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, DangerCrimson.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = DangerCrimson,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    InAppDownloadState.Idle -> Unit
                }

                if (release.forceUpdate && downloadState is InAppDownloadState.Idle) {
                    Text(
                        text = "This update includes critical fixes and is required to continue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandAmber
                    )
                }

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (val state = downloadState) {
                        is InAppDownloadState.Downloading -> {
                            TextButton(
                                onClick = {
                                    cancelActiveDownload()
                                    downloadState = InAppDownloadState.Idle
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("update_cancel_button")
                            ) {
                                Text("Cancel", color = taskyColors.textSecondary)
                            }
                        }

                        is InAppDownloadState.ReadyToInstall -> {
                            if (!release.forceUpdate) {
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("update_later_button")
                                ) {
                                    Text("Later", color = taskyColors.textSecondary)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Button(
                                onClick = { triggerInstallOrPermission(state.apkFile) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = OnGoldDark
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("update_install_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.InstallMobile,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Install now", fontWeight = FontWeight.Bold)
                            }
                        }

                        is InAppDownloadState.NeedsInstallPermission -> {
                            if (!release.forceUpdate) {
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("update_later_button")
                                ) {
                                    Text("Later", color = taskyColors.textSecondary)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Button(
                                onClick = { triggerInstallOrPermission(state.apkFile) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = OnGoldDark
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("update_grant_install_permission_button")
                            ) {
                                Text("Allow & Install", fontWeight = FontWeight.Bold)
                            }
                        }

                        is InAppDownloadState.Error -> {
                            if (!release.forceUpdate) {
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("update_later_button")
                                ) {
                                    Text("Later", color = taskyColors.textSecondary)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Button(
                                onClick = { startDownload() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = OnGoldDark
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("update_retry_button")
                            ) {
                                Text("Retry", fontWeight = FontWeight.Bold)
                            }
                        }

                        InAppDownloadState.Idle -> {
                            if (!release.forceUpdate) {
                                TextButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("update_later_button")
                                ) {
                                    Text("Later", color = taskyColors.textSecondary)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Button(
                                onClick = { startDownload() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accentColor,
                                    contentColor = OnGoldDark
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("update_now_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Click to Download", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
