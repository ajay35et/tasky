package com.example.ui.legacy.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.TaskViewModel
import com.example.ui.legacy.theme.*
import kotlinx.coroutines.delay

@Composable
fun DashboardSkeletonScreen(brush: Brush) {
    val taskyColors = LocalTaskyColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp)
    ) {
        // Top Bar skeleton
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .width(120.dp)
                        .height(14.dp)
                        .background(brush, shape = CircleShape)
                )
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .width(200.dp)
                        .height(28.dp)
                        .background(brush, shape = RoundedCornerShape(8.dp))
                )
            }
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(brush, shape = CircleShape)
            )
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Next Reminder Card skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .border(1.dp, taskyColors.hairlineSoft, RoundedCornerShape(24.dp))
                .background(brush, shape = RoundedCornerShape(24.dp))
        )

        Spacer(modifier = Modifier.height(14.dp))

        // Grid of Stats Cards skeleton
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(168.dp)
                    .border(1.dp, taskyColors.hairlineSoft, RoundedCornerShape(24.dp))
                    .background(brush, shape = RoundedCornerShape(24.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                        .border(1.dp, taskyColors.hairlineSoft, RoundedCornerShape(24.dp))
                        .background(brush, shape = RoundedCornerShape(24.dp))
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                        .border(1.dp, taskyColors.hairlineSoft, RoundedCornerShape(24.dp))
                        .background(brush, shape = RoundedCornerShape(24.dp))
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Section Title skeleton
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(brush, shape = CircleShape)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .width(130.dp)
                    .height(18.dp)
                    .background(brush, shape = RoundedCornerShape(6.dp))
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        // List of Task Cards skeleton
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(3) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(82.dp)
                        .border(1.dp, taskyColors.hairlineSoft, RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(24.dp))
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .background(brush, shape = CircleShape)
                    )
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.68f)
                                .height(16.dp)
                                .background(brush, shape = RoundedCornerShape(6.dp))
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .width(110.dp)
                                .height(12.dp)
                                .background(brush, shape = RoundedCornerShape(6.dp))
                        )
                    }
                    Box(
                        modifier = Modifier
                            .width(56.dp)
                            .height(24.dp)
                            .background(brush, shape = CircleShape)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        // Bottom Nav Bar skeleton
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .background(taskyColors.navBar, shape = RoundedCornerShape(24.dp))
                .border(1.dp, taskyColors.hairlineSoft, RoundedCornerShape(24.dp))
                .padding(horizontal = 28.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(3) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .background(brush, shape = CircleShape)
                )
            }
        }
    }
}

@Composable
fun SplashScreen(
    viewModel: TaskViewModel,
    onNavigateToDashboard: () -> Unit
) {
    val isBiometricEnabled by viewModel.biometricLock.collectAsState()
    var showPinGate by remember { mutableStateOf(false) }
    var pinText by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    val animationsEnabled = rememberAnimationsEnabled()

    val brush = taskyShimmerBrush()
    val taskyColors = LocalTaskyColors.current
    val primary = MaterialTheme.colorScheme.primary

    LaunchedEffect(Unit) {
        delay(if (animationsEnabled) 1400 else 300)
        if (isBiometricEnabled) {
            showPinGate = true
        } else {
            onNavigateToDashboard()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        if (!showPinGate) {
            DashboardSkeletonScreen(brush = brush)
        }

        AnimatedVisibility(
            visible = showPinGate,
            enter = fadeIn(tween(if (animationsEnabled) 220 else 0))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Tasky Bell Logo with gold glow
                Box(
                    modifier = Modifier
                        .size(116.dp)
                        .drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        primary.copy(alpha = 0.42f),
                                        BrandAmber.copy(alpha = 0.16f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width / 2f, size.height / 2f),
                                    radius = size.maxDimension * 0.85f
                                ),
                                radius = size.maxDimension * 0.85f,
                                center = Offset(size.width / 2f, size.height / 2f)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.app_icon_bell_clean),
                        contentDescription = "Tasky logo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(92.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-4).dp, y = (-4).dp)
                            .size(32.dp)
                            .background(primary, shape = CircleShape)
                            .border(2.dp, MaterialTheme.colorScheme.background, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "Tasky bell",
                            tint = OnGoldDark,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = "Unlock Tasky",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Enter your 4-digit security PIN to continue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = taskyColors.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(28.dp))

                TaskyCard(
                    modifier = Modifier.widthIn(max = 420.dp),
                    contentPadding = PaddingValues(20.dp)
                ) {
                    OutlinedTextField(
                        value = pinText,
                        onValueChange = {
                            if (it.length <= 4 && it.all { char -> char.isDigit() }) {
                                pinText = it
                                pinError = false
                            }
                        },
                        label = { Text("Security PIN") },
                        placeholder = { Text("••••") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        isError = pinError,
                        shape = RoundedCornerShape(20.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = taskyColors.cardSubtle,
                            unfocusedContainerColor = taskyColors.cardSubtle,
                            focusedBorderColor = primary,
                            unfocusedBorderColor = taskyColors.hairlineStrong,
                            errorBorderColor = DangerRed,
                            cursorColor = primary,
                            focusedLabelColor = primary,
                            unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (pinError) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Invalid PIN. Please try again.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    TaskyPrimaryButton(
                        text = "Unlock",
                        onClick = {
                            if (pinText == "1234" || pinText.isEmpty()) {
                                showPinGate = false
                                onNavigateToDashboard()
                            } else {
                                pinError = true
                                pinText = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(
                    onClick = {
                        showPinGate = false
                        onNavigateToDashboard()
                    }
                ) {
                    Text(
                        text = "Bypass (Demo)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
