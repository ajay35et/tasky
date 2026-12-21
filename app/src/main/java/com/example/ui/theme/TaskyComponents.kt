package com.example.ui.theme

import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.DefaultCategories
import com.example.ui.components.CategoryIcon
import com.example.util.RecurrenceUtils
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
        targetValue = if (isPressed && enabled && animationsEnabled) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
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
            delay((index.coerceAtMost(7) * 45).toLong())
            shown = true
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = if (animationsEnabled) 220 else 0),
        label = "stagger_alpha"
    )
    val offsetY by animateDpAsState(
        targetValue = if (shown) 0.dp else 10.dp,
        animationSpec = tween(durationMillis = if (animationsEnabled) 220 else 0),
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TaskyCard(
    modifier: Modifier = Modifier,
    containerColor: Color = LocalTaskyColors.current.card,
    borderColor: Color = LocalTaskyColors.current.divider,
    cornerRadius: Dp = 28.dp,
    elevation: Dp = 0.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }
    val baseModifier = modifier
        .let { if (elevation > 0.dp) it.shadow(elevation, shape, clip = false) else it }
        .let {
            if (onClick != null || onLongClick != null) {
                it
                    .taskyPressScale(interactionSource)
                    .clip(shape)
                    .combinedClickable(
                        interactionSource = interactionSource,
                        indication = ripple(),
                        onClick = { onClick?.invoke() },
                        onLongClick = onLongClick
                    )
            } else {
                it.clip(shape)
            }
        }
        .background(containerColor, shape)
        .border(1.dp, borderColor, shape)

    Column(
        modifier = baseModifier.padding(contentPadding),
        content = content
    )
}

@Composable
fun TaskySectionLabel(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            letterSpacing = 1.2.sp
        ),
        color = LocalTaskyColors.current.muted,
        modifier = modifier.padding(horizontal = 4.dp)
    )
}

@Composable
fun TaskyChip(
    label: String,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalTaskyColors.current.cardSubtle,
    contentColor: Color = LocalTaskyColors.current.ink,
    borderColor: Color = Color.Transparent,
    leadingIcon: ImageVector? = null,
    showDot: Boolean = false,
    dotColor: Color = contentColor,
    onClick: (() -> Unit)? = null
) {
    val shape = CircleShape
    val clickMod = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(shape)
            .clickable(onClick = onClick)
    } else {
        Modifier.clip(shape)
    }

    Row(
        modifier = modifier
            .then(clickMod)
            .background(containerColor, shape)
            .let { if (borderColor != Color.Transparent) it.border(1.dp, borderColor, shape) else it }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showDot) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape)
            )
        }
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.sp,
                fontSize = 12.sp
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TaskyToggle(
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
            checkedThumbColor = Color.White,
            checkedTrackColor = accentColor,
            checkedBorderColor = accentColor,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = if (taskyColors.isDark) taskyColors.outline else Color(0xFFD9D5EA),
            uncheckedBorderColor = Color.Transparent
        )
    )
}

@Composable
fun TaskySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary
) = TaskyToggle(checked, onCheckedChange, modifier, accentColor)

@Composable
fun TaskyPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val interactionSource = remember { MutableInteractionSource() }
    val taskyColors = LocalTaskyColors.current
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = CircleShape,
        modifier = modifier
            .height(52.dp)
            .taskyPressScale(interactionSource, enabled = enabled),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = taskyColors.cardSubtle,
            disabledContentColor = taskyColors.muted
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TaskyOutlineButton(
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
            .height(50.dp)
            .taskyPressScale(interactionSource, enabled = enabled),
        border = BorderStroke(1.2.dp, taskyColors.outline),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = taskyColors.ink
        ),
        contentPadding = PaddingValues(horizontal = 18.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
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
) = TaskyOutlineButton(text, onClick, modifier, enabled, icon)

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
            .height(50.dp)
            .taskyPressScale(interactionSource),
        colors = ButtonDefaults.buttonColors(
            containerColor = TaskyDanger,
            contentColor = Color.White
        ),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}

@Composable
fun TaskyIconCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalTaskyColors.current.card,
    contentColor: Color = LocalTaskyColors.current.ink,
    borderColor: Color = LocalTaskyColors.current.divider,
    showDot: Boolean = false,
    dotColor: Color = TaskyDanger,
    visualSize: Dp = 44.dp
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .taskyPressScale(interactionSource)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp),
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(visualSize)
                .background(containerColor, CircleShape)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            if (showDot) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 8.dp, end = 8.dp)
                        .size(8.dp)
                        .background(dotColor, CircleShape)
                        .border(1.5.dp, containerColor, CircleShape)
                )
            }
        }
    }
}

@Composable
fun CategoryPastelIcon(
    categoryName: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    cornerRadius: Dp = 14.dp,
    backgroundColor: Color = pastelColorForCategory(categoryName)
) {
    val isStatic = DefaultCategories.isReservedCategory(categoryName)
    Box(
        modifier = modifier
            .size(size)
            .background(backgroundColor, RoundedCornerShape(cornerRadius)),
        contentAlignment = Alignment.Center
    ) {
        if (isStatic) {
            Icon(
                imageVector = Icons.Rounded.PushPin,
                contentDescription = "Static task",
                tint = Color(0xFF607D8B),
                modifier = Modifier.size(size * 0.56f)
            )
        } else {
            CategoryIcon(
                categoryName = categoryName,
                size = size * 0.62f,
                animated = false
            )
        }
    }
}

@Composable
fun RepeatIconBadge(
    repeatRule: String,
    repeatInterval: Int = 1,
    onColoredCard: Boolean = false,
    modifier: Modifier = Modifier,
    iconSize: Dp = 15.dp
) {
    if (repeatRule.isBlank() || repeatRule.equals("NONE", ignoreCase = true)) return
    val label = RecurrenceUtils.repeatLabel(repeatRule, repeatInterval).ifBlank { "Repeating task" }
    if (onColoredCard) {
        Box(
            modifier = modifier
                .size(iconSize + 7.dp)
                .background(Color.White.copy(alpha = 0.94f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Repeat,
                contentDescription = label,
                tint = Color(0xFFE5484D),
                modifier = Modifier.size(iconSize - 1.dp)
            )
        }
    } else {
        Icon(
            imageVector = Icons.Rounded.Repeat,
            contentDescription = label,
            tint = Color(0xFFE5484D),
            modifier = modifier.size(iconSize)
        )
    }
}

@Composable
fun ShutDownConfirmDialog(
    onConfirmShutDown: () -> Unit,
    onCancel: () -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = if (taskyColors.isDark) taskyColors.cardElevated else taskyColors.card,
        shape = RoundedCornerShape(32.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(taskyColors.dangerBg, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = TaskyDanger,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Shut down Tasky?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = taskyColors.ink
            )
        },
        text = {
            Text(
                text = "Reminders, notifications and pop-ups will stop completely until you activate the app again.",
                style = MaterialTheme.typography.bodyMedium,
                color = taskyColors.muted
            )
        },
        confirmButton = {
            TaskyDangerButton(
                text = "Shut down",
                onClick = onConfirmShutDown,
                modifier = Modifier.testTag("confirm_shutdown_button")
            )
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("cancel_shutdown_button")
            ) {
                Text(
                    text = "Cancel",
                    color = taskyColors.textSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
fun TaskyInactiveDialog(
    onActivate: () -> Unit,
    onLater: () -> Unit
) {
    val taskyColors = LocalTaskyColors.current
    AlertDialog(
        onDismissRequest = onLater,
        containerColor = if (taskyColors.isDark) taskyColors.cardElevated else taskyColors.card,
        shape = RoundedCornerShape(32.dp),
        icon = {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(taskyColors.cardSubtle, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.PowerSettingsNew,
                    contentDescription = null,
                    tint = taskyColors.muted,
                    modifier = Modifier.size(26.dp)
                )
            }
        },
        title = {
            Text(
                text = "Tasky is inactive",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = taskyColors.ink
            )
        },
        text = {
            Text(
                text = "Reminders and pop-ups are off. Activate the app to get your tasks on time.",
                style = MaterialTheme.typography.bodyMedium,
                color = taskyColors.muted
            )
        },
        confirmButton = {
            TaskyPrimaryButton(
                text = "Activate",
                onClick = onActivate,
                modifier = Modifier.testTag("activate_app_dialog_button")
            )
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("inactive_later_dialog_button")
            ) {
                Text(
                    text = "Later",
                    color = taskyColors.textSecondary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    )
}

@Composable
fun taskyShimmerBrush(): Brush {
    val taskyColors = LocalTaskyColors.current
    val base = taskyColors.cardSubtle
    val highlight = if (taskyColors.isDark) taskyColors.outline.copy(alpha = 0.5f) else Color.White
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translate by transition.animateFloat(
        initialValue = 0f,
        targetValue = 900f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmer_offset"
    )
    return Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset.Zero,
        end = Offset(translate, translate)
    )
}

@Composable
fun TaskyCircularCheckbox(
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    uncheckedBorder: Color = LocalTaskyColors.current.outline,
    checkmarkColor: Color = MaterialTheme.colorScheme.onPrimary
) {
    val taskyColors = LocalTaskyColors.current
    val bgColor by animateColorAsState(
        targetValue = if (checked) accentColor else Color.Transparent,
        animationSpec = tween(180),
        label = "checkbox_bg"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .background(bgColor, CircleShape)
                .border(
                    width = if (checked) 0.dp else 1.8.dp,
                    color = if (checked) Color.Transparent else if (taskyColors.isDark) uncheckedBorder else uncheckedBorder,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Completed",
                    tint = checkmarkColor,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

enum class TaskyTab {
    HOME, CALENDAR, TASKS, SETTINGS
}

@Composable
fun TaskyPillNavBar(
    currentTab: TaskyTab,
    onNavigateToHome: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val taskyColors = LocalTaskyColors.current
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary

    Surface(
        shape = CircleShape,
        color = taskyColors.navBar,
        shadowElevation = 10.dp,
        modifier = modifier.height(64.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val items = listOf(
                Triple(TaskyTab.HOME, "Home", Icons.Rounded.Home),
                Triple(TaskyTab.CALENDAR, "Calendar", Icons.Rounded.CalendarMonth),
                Triple(TaskyTab.TASKS, "Tasks", Icons.Rounded.Checklist),
                Triple(TaskyTab.SETTINGS, "Settings", Icons.Rounded.Tune)
            )

            items.forEach { (tab, label, icon) ->
                val isSelected = currentTab == tab
                val bg by animateColorAsState(
                    targetValue = if (isSelected) accent else taskyColors.navInactiveFill,
                    animationSpec = tween(180),
                    label = "nav_pill_bg"
                )
                val iconTint by animateColorAsState(
                    targetValue = if (isSelected) onAccent else taskyColors.navInactiveIcon,
                    animationSpec = tween(180),
                    label = "nav_pill_icon"
                )
                val onClick = when (tab) {
                    TaskyTab.HOME -> onNavigateToHome
                    TaskyTab.CALENDAR -> onNavigateToCalendar
                    TaskyTab.TASKS -> onNavigateToTasks
                    TaskyTab.SETTINGS -> onNavigateToSettings
                }
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(bg, CircleShape)
                        .clickable { if (!isSelected) onClick() }
                        .testTag("nav_${tab.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = iconTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun TaskyAddFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .size(64.dp)
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.36f), Color.Transparent),
                        center = Offset(size.width / 2f, size.height / 2f + 4.dp.toPx()),
                        radius = size.maxDimension * 0.72f
                    ),
                    radius = size.maxDimension * 0.72f,
                    center = Offset(size.width / 2f, size.height / 2f + 4.dp.toPx())
                )
            }
            .shadow(elevation = 10.dp, shape = CircleShape, spotColor = accent, ambientColor = accent)
            .taskyPressScale(interactionSource)
            .clip(CircleShape)
            .background(accent, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = onAccent.copy(alpha = 0.2f)),
                onClick = onClick
            )
            .testTag("add_task_fab"),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Add task",
            tint = onAccent,
            modifier = Modifier.size(28.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TaskyUpdateFabButton(
    versionName: String,
    isBeta: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val taskyColors = LocalTaskyColors.current
    val animationsEnabled = rememberAnimationsEnabled()
    val accent = if (isBeta) InfoBlue else MaterialTheme.colorScheme.primary
    val bg = taskyColors.card
    val tooltipText = "Update available v$versionName"
    val interactionSource = remember { MutableInteractionSource() }

    val pulseScale = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "update_btn_pulse")
        val scale by transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "update_btn_scale"
        )
        scale
    } else {
        1.0f
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberPlainTooltipPositionProvider(),
        tooltip = { PlainTooltip { Text(tooltipText) } },
        state = rememberTooltipState()
    ) {
        Box(
            modifier = modifier
                .size(48.dp)
                .graphicsLayer {
                    scaleX = pulseScale
                    scaleY = pulseScale
                }
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = 0.34f), Color.Transparent),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = size.maxDimension * 0.78f
                        ),
                        radius = size.maxDimension * 0.78f,
                        center = Offset(size.width / 2f, size.height / 2f)
                    )
                }
                .taskyPressScale(interactionSource)
                .clip(CircleShape)
                .background(bg, CircleShape)
                .border(1.8.dp, accent, CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(),
                    onClick = onClick
                )
                .testTag("update_available_fab_button"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Download,
                contentDescription = tooltipText,
                tint = accent,
                modifier = Modifier.size(22.dp)
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 8.dp, end = 8.dp)
                    .size(9.dp)
                    .background(TaskyDanger, CircleShape)
                    .border(1.5.dp, bg, CircleShape)
            )
        }
    }
}

@Composable
fun TaskyFloatingBottomDock(
    currentTab: TaskyTab,
    onNavigateToHome: () -> Unit,
    onNavigateToCalendar: () -> Unit,
    onNavigateToTasks: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
    updateButton: (@Composable () -> Unit)? = null
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.End
    ) {
        if (updateButton != null) {
            Box(
                modifier = Modifier
                    .padding(end = 8.dp, bottom = 12.dp)
            ) {
                updateButton()
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            TaskyPillNavBar(
                currentTab = currentTab,
                onNavigateToHome = onNavigateToHome,
                onNavigateToCalendar = onNavigateToCalendar,
                onNavigateToTasks = onNavigateToTasks,
                onNavigateToSettings = onNavigateToSettings
            )
            TaskyAddFab(onClick = onAddClick)
        }
    }
}

@Composable
fun taskyTextFieldColors(
    accentColor: Color = MaterialTheme.colorScheme.primary
): TextFieldColors {
    val taskyColors = LocalTaskyColors.current
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = taskyColors.card,
        unfocusedContainerColor = taskyColors.card,
        focusedBorderColor = accentColor,
        unfocusedBorderColor = taskyColors.outline,
        cursorColor = accentColor,
        focusedLabelColor = accentColor,
        unfocusedLabelColor = taskyColors.muted,
        focusedTextColor = taskyColors.ink,
        unfocusedTextColor = taskyColors.ink,
        focusedPlaceholderColor = taskyColors.muted,
        unfocusedPlaceholderColor = taskyColors.muted
    )
}
