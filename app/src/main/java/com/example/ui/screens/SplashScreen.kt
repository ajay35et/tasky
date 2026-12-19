package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.ui.TaskViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    viewModel: TaskViewModel,
    onNavigateToDashboard: () -> Unit
) {
    val isBiometricEnabled by viewModel.biometricLock.collectAsState()
    val hasLoadedData by viewModel.hasLoadedInitialData.collectAsState()
    // Keep tasks Flow subscribed while on splash so initial load completes immediately
    viewModel.tasks.collectAsState()
    var showPinGate by remember { mutableStateOf(false) }
    var pinText by remember { mutableStateOf("") }
    var pinError by remember { mutableStateOf(false) }
    var minDelayElapsed by remember { mutableStateOf(false) }
    var maxWaitElapsed by remember { mutableStateOf(false) }
    var didHandOff by remember { mutableStateOf(false) }
    val animationsEnabled = rememberAnimationsEnabled()
    val taskyColors = LocalTaskyColors.current
    val accent = MaterialTheme.colorScheme.primary
    val brush = taskyShimmerBrush()

    LaunchedEffect(Unit) {
        delay(if (animationsEnabled) 700L else 250L)
        minDelayElapsed = true
    }

    LaunchedEffect(Unit) {
        delay(if (animationsEnabled) 1500L else 500L)
        maxWaitElapsed = true
    }

    LaunchedEffect(minDelayElapsed, hasLoadedData, maxWaitElapsed) {
        if (!didHandOff && ((minDelayElapsed && hasLoadedData) || maxWaitElapsed)) {
            didHandOff = true
            if (isBiometricEnabled) {
                showPinGate = true
            } else {
                onNavigateToDashboard()
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(taskyColors.screenBg),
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
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .background(taskyColors.primaryTint, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Locked",
                        tint = accent,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Unlock",
                    style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
                    color = taskyColors.ink,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Enter your 4-digit security PIN to continue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = taskyColors.muted,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(24.dp))

                TaskyCard(
                    modifier = Modifier.widthIn(max = 400.dp),
                    contentPadding = PaddingValues(20.dp)
                ) {
                    OutlinedTextField(
                        value = pinText,
                        onValueChange = {
                            if (it.length <= 4 && it.all { c -> c.isDigit() }) {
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
                        shape = RoundedCornerShape(18.dp),
                        colors = taskyTextFieldColors(accent),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pinError) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Invalid PIN. Please try again.",
                            color = taskyColors.dangerText,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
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

                Spacer(modifier = Modifier.height(10.dp))
                TextButton(onClick = {
                    showPinGate = false
                    onNavigateToDashboard()
                }) {
                    Text("Bypass (Demo)", color = taskyColors.muted)
                }
            }
        }
    }
}

@Composable
fun DashboardSkeletonScreen(brush: Brush) {
    val taskyColors = LocalTaskyColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(taskyColors.screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header: Avatar + greeting bars + bell circle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(brush, CircleShape)
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(
                        modifier = Modifier
                            .width(88.dp)
                            .height(12.dp)
                            .background(brush, CircleShape)
                    )
                    Box(
                        modifier = Modifier
                            .width(124.dp)
                            .height(16.dp)
                            .background(brush, CircleShape)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(brush, CircleShape)
            )
        }

        // Headline bars
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.56f)
                    .height(30.dp)
                    .background(brush, RoundedCornerShape(12.dp))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.74f)
                    .height(30.dp)
                    .background(brush, RoundedCornerShape(12.dp))
            )
        }

        // Two stat cards (Daily goal & Streak)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(82.dp)
                    .background(brush, RoundedCornerShape(28.dp))
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(82.dp)
                    .background(brush, RoundedCornerShape(28.dp))
            )
        }

        // Hero card
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(162.dp)
                .background(brush, RoundedCornerShape(28.dp))
        )

        // Two task rows
        repeat(2) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(74.dp)
                    .background(brush, RoundedCornerShape(28.dp))
            )
        }

        Spacer(modifier = Modifier.weight(1f))

        // Floating pill nav bar + circular + button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(248.dp)
                    .height(64.dp)
                    .background(brush, CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .background(brush, CircleShape)
            )
        }
    }
}
