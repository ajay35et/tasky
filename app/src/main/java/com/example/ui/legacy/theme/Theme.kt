package com.example.ui.legacy.theme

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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

data class TaskyExtendedColors(
    val isDark: Boolean = true,
    val cardElevated: Color = CardElevated,
    val cardSubtle: Color = CardSubtle,
    val navBar: Color = NavBarObsidian,
    val hairlineSoft: Color = HairlineSoft,
    val hairlineMedium: Color = HairlineMedium,
    val hairlineStrong: Color = HairlineStrong,
    val glassFill: Color = GlassFill,
    val textSecondary: Color = WarmWhiteSecondary,
    val disabledText: Color = DisabledBrown,
    val amber: Color = BrandAmber,
    val cream: Color = BrandCream,
    val winGreen: Color = WinGreen,
    val winChipBg: Color = WinChipBg,
    val dangerCrimson: Color = DangerCrimson,
    val maroonFill: Color = MaroonFill,
    val infoBlue: Color = InfoBlue,
    val infoCyan: Color = InfoCyan
)

val LocalTaskyColors = staticCompositionLocalOf { TaskyExtendedColors() }

private val DarkColorScheme = darkColorScheme(
    primary = BrandGold,
    onPrimary = OnGoldDark,
    secondary = BrandAmber,
    onSecondary = OnGoldDark,
    tertiary = BrandCream,
    onTertiary = OnGoldDark,
    primaryContainer = CardElevated,
    onPrimaryContainer = WarmWhite,
    background = WarmObsidian,
    onBackground = WarmWhite,
    surface = CardSurface,
    onSurface = WarmWhite,
    surfaceVariant = CardElevated,
    onSurfaceVariant = MutedGrey,
    outline = HairlineStrong,
    outlineVariant = HairlineSoft,
    error = DangerRed,
    onError = WarmWhite,
    errorContainer = PosterBottom,
    onErrorContainer = WarmWhite
)

private val AmoledColorScheme = DarkColorScheme.copy(
    background = AmoledBackground
)

private val LightColorScheme = lightColorScheme(
    primary = BrandGold,
    onPrimary = OnGoldDark,
    secondary = BrandAmber,
    onSecondary = OnGoldDark,
    tertiary = DeepAmberBrown,
    onTertiary = WarmWhite,
    primaryContainer = LightCardElevated,
    onPrimaryContainer = OnGoldDark,
    background = WarmCreamBg,
    onBackground = OnGoldDark,
    surface = LightCardSurface,
    onSurface = OnGoldDark,
    surfaceVariant = LightCardElevated,
    onSurfaceVariant = LightMutedBrown,
    outline = LightHairlineStrong,
    outlineVariant = LightHairlineSoft,
    error = DangerRed,
    onError = WarmWhite,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = MaroonFill
)

@Composable
fun MyApplicationTheme(
    theme: String = "DARK", // "SYSTEM", "LIGHT", "DARK", "AMOLED"
    customAccentColor: String = "#FFD642",
    content: @Composable () -> Unit,
) {
    val isDark = when (theme) {
        "LIGHT" -> false
        "DARK", "AMOLED" -> true
        else -> isSystemInDarkTheme()
    }

    val parsedColor = if (customAccentColor.equals("#FFD700", ignoreCase = true) ||
        customAccentColor.equals("#FFD642", ignoreCase = true)
    ) {
        BrandGold
    } else {
        try {
            Color(android.graphics.Color.parseColor(customAccentColor))
        } catch (e: Exception) {
            BrandGold
        }
    }

    val baseColorScheme = when {
        theme == "AMOLED" -> AmoledColorScheme
        isDark -> DarkColorScheme
        else -> LightColorScheme
    }

    val onPrimaryContrast = if (parsedColor.luminance() > 0.45f) OnGoldDark else WarmWhite

    val finalColorScheme = baseColorScheme.copy(
        primary = parsedColor,
        onPrimary = onPrimaryContrast
    )

    val extendedColors = if (isDark) {
        TaskyExtendedColors(
            isDark = true,
            cardElevated = CardElevated,
            cardSubtle = CardSubtle,
            navBar = if (theme == "AMOLED") AmoledBackground else NavBarObsidian,
            hairlineSoft = HairlineSoft,
            hairlineMedium = HairlineMedium,
            hairlineStrong = HairlineStrong,
            glassFill = GlassFill,
            textSecondary = WarmWhiteSecondary,
            disabledText = DisabledBrown,
            amber = BrandAmber,
            cream = BrandCream,
            winGreen = WinGreen,
            winChipBg = WinChipBg,
            dangerCrimson = DangerCrimson,
            maroonFill = MaroonFill,
            infoBlue = InfoBlue,
            infoCyan = InfoCyan
        )
    } else {
        TaskyExtendedColors(
            isDark = false,
            cardElevated = LightCardElevated,
            cardSubtle = LightCardSubtle,
            navBar = LightNavBar,
            hairlineSoft = LightHairlineSoft,
            hairlineMedium = LightHairlineSoft,
            hairlineStrong = LightHairlineStrong,
            glassFill = Color(0x0D1A1200),
            textSecondary = LightMutedBrown,
            disabledText = Color(0xFF9C8B70),
            amber = BrandAmber,
            cream = BrandCream,
            winGreen = Color(0xFF2D7A1E),
            winChipBg = Color(0xFFE4F7DC),
            dangerCrimson = DangerCrimson,
            maroonFill = MaroonFill,
            infoBlue = InfoBlue,
            infoCyan = Color(0xFF0077B6)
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
                window.navigationBarColor = extendedColors.navBar.toArgb()

                val insetsController = WindowCompat.getInsetsController(window, view)
                insetsController.isAppearanceLightStatusBars = !isDark
                insetsController.isAppearanceLightNavigationBars = !isDark
            }
        }
    }

    CompositionLocalProvider(LocalTaskyColors provides extendedColors) {
        MaterialTheme(
            colorScheme = finalColorScheme,
            typography = Typography,
            shapes = TaskyShapes,
            content = content
        )
    }
}
