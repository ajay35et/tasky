package com.example.ui.legacy.theme

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.ListAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun rememberAnimationsEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            val scale = Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
            scale > 0f
        } catch (_: Exception) {
            true
        }
    }
}

fun Modifier.taskyPressScale(
    interactionSource: MutableInteractionSource,
    enabled: Boolean = true
): Modifier = composed {
    val animationsEnabled = rememberAnimationsEnabled()
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled && animationsEnabled) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "press_scale"
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun TaskyStaggeredReveal(
    index: Int,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val animationsEnabled = rememberAnimationsEnabled()
    var shown by remember { mutableStateOf(!animationsEnabled) }

    LaunchedEffect(animationsEnabled) {
        if (animationsEnabled && !shown) {
            delay((index.coerceAtMost(8) * 60).toLong())
            shown = true
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 260 else 0),
        label = "stagger_alpha"
    )
    val offsetY by animateDpAsState(
        targetValue = if (shown) 0.dp else 12.dp,
        animationSpec = tween(durationMillis = if (animationsEnabled) 260 else 0),
        label = "stagger_y"
    )

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha
            translationY = offsetY.toPx()
        }
    ) {
        content()
    }
}

@Composable
fun TaskyAnimatedNumber(
    targetValue: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    suffix: String = ""
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val animatedInt by animateIntAsState(
        targetValue = targetValue,
        animationSpec = tween(
            durationMillis = if (animationsEnabled) 600 else 0,
            easing = EaseInOutSine
        ),
        label = "count_up"
    )

    if (!animationsEnabled) {
        Text(
            text = "$targetValue$suffix",
            style = style.tnum(),
            color = color,
            modifier = modifier
        )
    } else {
        AnimatedContent(
            targetState = animatedInt,
            transitionSpec = {
                (slideInVertically(animationSpec = tween(200)) { it / 2 } + fadeIn(tween(200)))
                    .togetherWith(slideOutVertically(animationSpec = tween(200)) { -it / 2 } + fadeOut(tween(140)))
            },
            label = "number_slide",
            modifier = modifier
        ) { value ->
            Text(
                text = "$value$suffix",
                style = style.tnum(),
                color = color,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskyCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = LocalTaskyColors.current.hairlineSoft,
    cornerRadius: Dp = 24.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val baseModifier = if (onClick != null || onLongClick != null) {
        modifier
            .taskyPressScale(interactionSource)
            .clip(shape)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = { onClick?.invoke() },
                onLongClick = onLongClick
            )
    } else {
        modifier
    }

    Card(
        modifier = baseModifier,
        shape = shape,
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun TaskyPosterCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val taskyColors = LocalTaskyColors.current
    val baseModifier = modifier
        .let { if (onClick != null) it.taskyPressScale(interactionSource) else it }
        .clip(shape)
        .background(
            brush = Brush.verticalGradient(listOf(PosterTop, PosterMid, PosterBottom)),
            shape = shape
        )
        .border(1.dp, taskyColors.hairlineMedium, shape)
        .let {
            if (onClick != null) {
                it.clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick
                )
            } else it
        }

    Column(
        modifier = baseModifier.padding(contentPadding),
        content = content
    )
}

@Composable
fun TaskyScreenHeader(
    eyebrow: String,
    title: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = eyebrow,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(modifier = Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
fun TaskySectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    onTrailingClick: (() -> Unit)? = null
) {
    val taskyColors = LocalTaskyColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(16.dp)
                    .background(MaterialTheme.colorScheme.primary, shape = CircleShape)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        if (trailingText != null) {
            val textModifier = if (onTrailingClick != null) {
                Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            } else Modifier
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium,
                color = if (onTrailingClick != null) MaterialTheme.colorScheme.primary else taskyColors.textSecondary,
                modifier = textModifier
            )
        }
    }
}

@Composable
fun TaskyPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val taskyColors = LocalTaskyColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val glowModifier = if (enabled) {
        Modifier.drawBehind {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        BrandAmber.copy(alpha = 0.28f),
                        Color.Transparent
                    ),
                    center = Offset(size.width / 2f, size.height / 2f),
                    radius = size.maxDimension * 0.65f
                ),
                radius = size.maxDimension * 0.65f,
                center = Offset(size.width / 2f, size.height / 2f)
            )
        }
    } else Modifier

    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        modifier = modifier
            .height(56.dp)
            .then(glowModifier)
            .taskyPressScale(interactionSource, enabled = enabled),
        colors = ButtonDefaults.buttonColors(
            containerColor = primaryColor,
            contentColor = OnGoldDark,
            disabledContainerColor = taskyColors.cardElevated,
            disabledContentColor = taskyColors.disabledText
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
            maxLines = 1
        )
    }
}

@Composable
fun TaskyOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    val taskyColors = LocalTaskyColors.current
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        modifier = modifier
            .height(52.dp)
            .taskyPressScale(interactionSource, enabled = enabled),
        border = BorderStroke(1.dp, taskyColors.hairlineStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onBackground
        )
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

@Composable
fun TaskyDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = CircleShape,
        modifier = modifier
            .height(52.dp)
            .taskyPressScale(interactionSource),
        colors = ButtonDefaults.buttonColors(
            containerColor = MaroonFill,
            contentColor = WarmWhite
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1
        )
    }
}

@Composable
fun TaskyStatusPill(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    showPulseDot: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val dotAlpha = if (showPulseDot && animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "pill_pulse")
        val a by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = EaseInOutSine),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pill_pulse_alpha"
        )
        a
    } else {
        1f
    }

    val shape = CircleShape
    val clickMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .then(clickMod)
            .background(color.copy(alpha = 0.16f), shape = shape)
            .border(1.dp, color.copy(alpha = 0.35f), shape = shape)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showPulseDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(color.copy(alpha = dotAlpha), shape = CircleShape)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun TaskyIconBadge(
    icon: ImageVector,
    tint: Color,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp
) {
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .size(size)
            .background(tint.copy(alpha = 0.16f), shape = shape)
            .border(1.dp, tint.copy(alpha = 0.25f), shape = shape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size * 0.52f)
        )
    }
}

@Composable
fun TaskySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val taskyColors = LocalTaskyColors.current
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = modifier,
        colors = SwitchDefaults.colors(
            checkedThumbColor = OnGoldDark,
            checkedTrackColor = accentColor,
            checkedBorderColor = accentColor,
            uncheckedThumbColor = MutedGrey,
            uncheckedTrackColor = taskyColors.cardSubtle,
            uncheckedBorderColor = taskyColors.hairlineMedium
        )
    )
}

@Composable
fun TaskySlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f
) {
    val taskyColors = LocalTaskyColors.current
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = modifier,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = taskyColors.amber,
            inactiveTrackColor = taskyColors.glassFill
        )
    )
}

@Composable
fun taskyShimmerBrush(
    showShimmer: Boolean = true,
    targetValue: Float = 1000f
): Brush {
    val animationsEnabled = rememberAnimationsEnabled()
    val taskyColors = LocalTaskyColors.current
    val base = MaterialTheme.colorScheme.surface
    val highlight = taskyColors.cardElevated

    return if (showShimmer && animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "shimmer_transition")
        val translateAnim by transition.animateFloat(
            initialValue = 0f,
            targetValue = targetValue,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "shimmer_anim"
        )
        Brush.linearGradient(
            colors = listOf(base, highlight, base),
            start = Offset.Zero,
            end = Offset(x = translateAnim, y = translateAnim)
        )
    } else {
        Brush.linearGradient(
            colors = listOf(base, base),
            start = Offset.Zero,
            end = Offset.Zero
        )
    }
}

enum class TaskyTab {
    HOME, CALENDAR, TASKS
}

@Composable
fun TaskyBottomBar(
    currentTab: TaskyTab,
    onNavigateToHome: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToTasks: () -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    val accent = MaterialTheme.colorScheme.primary

    Column(modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(thickness = 1.dp, color = taskyColors.hairlineSoft)
        NavigationBar(
            containerColor = taskyColors.navBar,
            tonalElevation = 0.dp,
            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            val items = listOf(
                Triple(TaskyTab.HOME, "Home", Pair(Icons.Filled.Dashboard, Icons.Outlined.Dashboard)),
                Triple(TaskyTab.CALENDAR, "Calendar", Pair(Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth)),
                Triple(TaskyTab.TASKS, "Tasks", Pair(Icons.Filled.ListAlt, Icons.Outlined.ListAlt))
            )

            items.forEach { (tab, label, icons) ->
                val isSelected = currentTab == tab
                val onClick = when (tab) {
                    TaskyTab.HOME -> onNavigateToHome
                    TaskyTab.CALENDAR -> onNavigateToCalendar
                    TaskyTab.TASKS -> onNavigateToTasks
                }
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { if (!isSelected) onClick() },
                    icon = {
                        Icon(
                            imageVector = if (isSelected) icons.first else icons.second,
                            contentDescription = label
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Medium,
                                letterSpacing = 0.sp
                            )
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = accent,
                        selectedTextColor = accent,
                        indicatorColor = accent.copy(alpha = 0.16f),
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}

@Composable
fun taskyTextFieldColors(
    accentColor: Color = MaterialTheme.colorScheme.primary
): TextFieldColors {
    val taskyColors = LocalTaskyColors.current
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = taskyColors.cardSubtle,
        unfocusedContainerColor = taskyColors.cardSubtle,
        focusedBorderColor = accentColor,
        unfocusedBorderColor = taskyColors.hairlineSoft,
        cursorColor = accentColor,
        focusedLabelColor = accentColor,
        unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        focusedTextColor = MaterialTheme.colorScheme.onSurface,
        unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
        focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
        unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
