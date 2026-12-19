package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class TaskyExtendedColors(
    val isDark: Boolean = false,
    val screenBg: Color = TaskyScreenBgLight,
    val card: Color = TaskyCardLight,
    val cardElevated: Color = TaskyCardLight,
    val cardSubtle: Color = TaskyCardSubtleLight,
    val divider: Color = TaskyDividerLight,
    val outline: Color = TaskyOutlineLight,
    val ink: Color = TaskyInkLight,
    val inkSecondary: Color = TaskyInkSecondaryLight,
    val textSecondary: Color = TaskyMutedLight,
    val muted: Color = TaskyMutedLight,
    val disabledText: Color = TaskyOutlineLight,
    val primaryDark: Color = TaskyPurpleDark,
    val primaryTint: Color = TaskyPurpleTintLight,
    val navBar: Color = NavPillLight,
    val navInactiveFill: Color = NavInactiveFillLight,
    val navInactiveIcon: Color = NavInactiveIconLight,
    val hairlineSoft: Color = TaskyDividerLight,
    val hairlineMedium: Color = TaskyOutlineLight,
    val hairlineStrong: Color = TaskyOutlineLight,
    val glassFill: Color = TaskyCardSubtleLight,
    val amber: Color = AccentGold,
    val cream: Color = PastelYellow,
    val winGreen: Color = TaskySuccessTextLight,
    val winChipBg: Color = TaskySuccessBgLight,
    val danger: Color = TaskyDanger,
    val dangerText: Color = TaskyDangerText,
    val dangerBg: Color = TaskyDangerBgLight,
    val dangerCrimson: Color = TaskyDanger,
    val maroonFill: Color = TaskyDangerText,
    val infoBlue: Color = AccentBlue,
    val infoCyan: Color = PastelBlue,
    val pastelPink: Color = PastelPink,
    val pastelBlue: Color = PastelBlue,
    val pastelYellow: Color = PastelYellow,
    val pastelGreen: Color = PastelGreen,
    val pastelRosePink: Color = PastelRosePink,
    val pastelInk: Color = PastelInk
)

val LocalTaskyColors = staticCompositionLocalOf { TaskyExtendedColors() }

private val LightColorScheme = lightColorScheme(
    primary = TaskyPurple,
    onPrimary = Color.White,
    secondary = TaskyPurpleDark,
    onSecondary = Color.White,
    tertiary = PastelYellow,
    onTertiary = PastelInk,
    primaryContainer = TaskyPurpleTintLight,
    onPrimaryContainer = TaskyInkLight,
    background = TaskyScreenBgLight,
    onBackground = TaskyInkLight,
    surface = TaskyCardLight,
    onSurface = TaskyInkLight,
    surfaceVariant = TaskyCardSubtleLight,
    onSurfaceVariant = TaskyMutedLight,
    outline = TaskyOutlineLight,
    outlineVariant = TaskyDividerLight,
    error = TaskyDanger,
    onError = Color.White,
    errorContainer = TaskyDangerBgLight,
    onErrorContainer = TaskyDangerText
)

private val DarkColorScheme = darkColorScheme(
    primary = TaskyPurpleLight,
    onPrimary = Color.White,
    secondary = TaskyPurple,
    onSecondary = Color.White,
    tertiary = PastelYellow,
    onTertiary = PastelInk,
    primaryContainer = TaskyPurpleTintDark,
    onPrimaryContainer = TaskyInkDark,
    background = TaskyScreenBgDark,
    onBackground = TaskyInkDark,
    surface = TaskyCardDark,
    onSurface = TaskyInkDark,
    surfaceVariant = TaskyCardSubtleDark,
    onSurfaceVariant = TaskyMutedDark,
    outline = TaskyOutlineDark,
    outlineVariant = TaskyDividerDark,
    error = TaskyDanger,
    onError = Color.White,
    errorContainer = TaskyDangerBgDark,
    onErrorContainer = TaskyDangerTextDark
)

@Composable
fun MyApplicationTheme(
    theme: String = "LIGHT", // "LIGHT", "DARK", "SYSTEM"
    customAccentColor: String = "#7462DB",
    content: @Composable () -> Unit,
) {
    val isDark = when (theme.uppercase()) {
        "DARK", "AMOLED" -> true
        "LIGHT" -> false
        else -> isSystemInDarkTheme()
    }

    val normalizedHex = if (customAccentColor.isBlank()) "#7462DB" else customAccentColor
    val parsedAccent = if (normalizedHex.equals("#7462DB", ignoreCase = true)) {
        if (isDark) TaskyPurpleLight else TaskyPurple
    } else {
        try {
            Color(android.graphics.Color.parseColor(normalizedHex))
        } catch (_: Exception) {
            if (isDark) TaskyPurpleLight else TaskyPurple
        }
    }

    val primaryDarkShade = lerp(parsedAccent, Color.Black, 0.18f)
    val primaryTintShade = if (isDark) {
        lerp(TaskyCardDark, parsedAccent, 0.20f)
    } else {
        lerp(Color.White, parsedAccent, 0.14f)
    }

    val onPrimaryContrast = if (parsedAccent.luminance() > 0.45f) TaskyInkLight else Color.White

    val baseScheme = if (isDark) DarkColorScheme else LightColorScheme
    val finalScheme = baseScheme.copy(
        primary = parsedAccent,
        onPrimary = onPrimaryContrast,
        secondary = primaryDarkShade,
        primaryContainer = primaryTintShade,
        onPrimaryContainer = if (isDark) TaskyInkDark else TaskyInkLight
    )

    val extendedColors = if (isDark) {
        TaskyExtendedColors(
            isDark = true,
            screenBg = if (theme.equals("AMOLED", ignoreCase = true)) Color.Black else TaskyScreenBgDark,
            card = TaskyCardDark,
            cardElevated = TaskyCardSubtleDark,
            cardSubtle = TaskyCardSubtleDark,
            divider = TaskyDividerDark,
            outline = TaskyOutlineDark,
            ink = TaskyInkDark,
            inkSecondary = TaskyInkSecondaryDark,
            textSecondary = TaskyMutedDark,
            muted = TaskyMutedDark,
            disabledText = TaskyOutlineDark,
            primaryDark = primaryDarkShade,
            primaryTint = primaryTintShade,
            navBar = NavPillDark,
            navInactiveFill = NavInactiveFillDark,
            navInactiveIcon = NavInactiveIconDark,
            hairlineSoft = TaskyDividerDark,
            hairlineMedium = TaskyOutlineDark,
            hairlineStrong = TaskyOutlineDark,
            glassFill = TaskyCardSubtleDark,
            amber = AccentGold,
            cream = PastelYellow,
            winGreen = TaskySuccessTextDark,
            winChipBg = TaskySuccessBgDark,
            danger = TaskyDanger,
            dangerText = TaskyDangerTextDark,
            dangerBg = TaskyDangerBgDark,
            dangerCrimson = TaskyDanger,
            maroonFill = TaskyDangerText,
            infoBlue = AccentBlue,
            infoCyan = PastelBlue
        )
    } else {
        TaskyExtendedColors(
            isDark = false,
            screenBg = TaskyScreenBgLight,
            card = TaskyCardLight,
            cardElevated = TaskyCardLight,
            cardSubtle = TaskyCardSubtleLight,
            divider = TaskyDividerLight,
            outline = TaskyOutlineLight,
            ink = TaskyInkLight,
            inkSecondary = TaskyInkSecondaryLight,
            textSecondary = TaskyMutedLight,
            muted = TaskyMutedLight,
            disabledText = TaskyOutlineLight,
            primaryDark = primaryDarkShade,
            primaryTint = primaryTintShade,
            navBar = NavPillLight,
            navInactiveFill = NavInactiveFillLight,
            navInactiveIcon = NavInactiveIconLight,
            hairlineSoft = TaskyDividerLight,
            hairlineMedium = TaskyOutlineLight,
            hairlineStrong = TaskyOutlineLight,
            glassFill = TaskyCardSubtleLight,
            amber = AccentGold,
            cream = PastelYellow,
            winGreen = TaskySuccessTextLight,
            winChipBg = TaskySuccessBgLight,
            danger = TaskyDanger,
            dangerText = TaskyDangerText,
            dangerBg = TaskyDangerBgLight,
            dangerCrimson = TaskyDanger,
            maroonFill = TaskyDangerText,
            infoBlue = AccentBlue,
            infoCyan = PastelBlue
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                @Suppress("DEPRECATION")
                window.statusBarColor = Color.Transparent.toArgb()
                @Suppress("DEPRECATION")
                window.navigationBarColor = Color.Transparent.toArgb()

                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalTaskyColors provides extendedColors) {
        MaterialTheme(
            colorScheme = finalScheme,
            typography = Typography,
            shapes = TaskyShapes,
            content = content
        )
    }
}
