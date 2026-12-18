package com.example.ui.components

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
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.update.AppUpdateChecker
import com.example.data.update.GitHubReleaseVersion
import com.example.ui.theme.BrandAmber
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.LocalTaskyColors
import com.example.ui.theme.OnGoldDark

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

    Dialog(
        onDismissRequest = {
            if (!release.forceUpdate) onDismiss()
        },
        properties = DialogProperties(
            dismissOnBackPress = !release.forceUpdate,
            dismissOnClickOutside = !release.forceUpdate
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

                if (release.forceUpdate) {
                    Text(
                        text = "This update includes critical fixes and is required to continue.",
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandAmber
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!release.forceUpdate) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("update_later_button")
                        ) {
                            Text("Later", color = taskyColors.textSecondary)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Button(
                        onClick = {
                            AppUpdateChecker.openReleaseDownload(context, release.apkUrl)
                            if (!release.forceUpdate) {
                                onDismiss()
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = OnGoldDark
                        ),
                        modifier = Modifier.testTag("update_now_button")
                    ) {
                        Text("Download update", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
