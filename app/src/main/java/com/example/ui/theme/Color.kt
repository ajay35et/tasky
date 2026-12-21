package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// New Tasky Light Palette (Default)
val TaskyScreenBgLight = Color(0xFFF6F5FB)
val TaskyCardLight = Color(0xFFFFFFFF)
val TaskyCardSubtleLight = Color(0xFFF1EFFA)
val TaskyDividerLight = Color(0xFFEFEDF8)
val TaskyOutlineLight = Color(0xFFCFCBE6)
val TaskyInkLight = Color(0xFF14131F)
val TaskyInkSecondaryLight = Color(0xFF3B3952)
val TaskyMutedLight = Color(0xFF6B6883)

// New Tasky Dark Palette
val TaskyScreenBgDark = Color(0xFF100F1A)
val TaskyCardDark = Color(0xFF1C1A2B)
val TaskyCardSubtleDark = Color(0xFF25233A)
val TaskyDividerDark = Color(0xFF2C2A42)
val TaskyOutlineDark = Color(0xFF3B3857)
val TaskyInkDark = Color(0xFFF6F5FB)
val TaskyInkSecondaryDark = Color(0xFFD4D1EA)
val TaskyMutedDark = Color(0xFFA9A6C0)

// Primary / Default Accent (Purple)
val TaskyPurple = Color(0xFF7462DB)
val TaskyPurpleDark = Color(0xFF5B49C4)
val TaskyPurpleLight = Color(0xFF8B7BF0)
val TaskyPurpleTintLight = Color(0xFFECE9FA)
val TaskyPurpleTintDark = Color(0xFF2B2648)

// Accent Presets
val AccentPurple = Color(0xFF7462DB)
val AccentGold = Color(0xFFFFB000)
val AccentPink = Color(0xFFF27BEF)
val AccentBlue = Color(0xFF4FB6F2)
val AccentGreen = Color(0xFF58C27D)

val TaskyAccentPresets: List<Pair<String, String>> = listOf(
    "#7462DB" to "Purple",
    "#FFB000" to "Gold",
    "#F27BEF" to "Pink",
    "#4FB6F2" to "Blue",
    "#58C27D" to "Green"
)

// Pastel Card Palette (text on these is always dark ink #14131F)
val PastelPink = Color(0xFFF9A8F5)
val PastelBlue = Color(0xFF8AD3FF)
val PastelYellow = Color(0xFFFFD566)
val PastelGreen = Color(0xFFCDEFB8)
val PastelRosePink = Color(0xFFFFD3D8)
val PastelInk = Color(0xFF14131F)

// Semantic Status Colors
val TaskyDanger = Color(0xFFE5484D)
val TaskyDangerText = Color(0xFF9E1C2B)
val TaskyDangerBgLight = Color(0xFFFFE4E8)
val TaskyDangerBgDark = Color(0xFF3A1A22)
val TaskyDangerTextDark = Color(0xFFFF8F99)

val TaskySuccessTextLight = Color(0xFF1F4D12)
val TaskySuccessBgLight = Color(0xFFDDF3D0)
val TaskySuccessTextDark = Color(0xFFA2E88A)
val TaskySuccessBgDark = Color(0xFF193215)

// Floating Dark Pill Nav Bar
val NavPillLight = Color(0xFF14131F)
val NavInactiveFillLight = Color(0xFF26243A)
val NavInactiveIconLight = Color(0xFFD4D1EA)

val NavPillDark = Color(0xFF0A0910)
val NavInactiveFillDark = Color(0xFF1C1A2B)
val NavInactiveIconDark = Color(0xFFA9A6C0)

// Compatibility aliases mapped cleanly to new design tokens
val BrandGold = AccentGold
val BrandAmber = Color(0xFFFFB000)
val OnGoldDark = TaskyInkLight
val WarmWhite = Color(0xFFFFFFFF)
val MutedGrey = TaskyMutedLight
val HairlineSoft = TaskyDividerLight
val HairlineStrong = TaskyOutlineLight
val WinGreen = Color(0xFF2E7D20)
val DangerCrimson = TaskyDanger
val DangerRed = TaskyDanger
val MaroonFill = TaskyDangerText
val InfoBlue = Color(0xFF4FB6F2)
val InfoCyan = Color(0xFF8AD3FF)
val CardSurface = TaskyCardDark
val CardElevated = TaskyCardSubtleDark
val CardSubtle = TaskyCardSubtleDark
val BrandCream = PastelYellow

val PastelStatic = Color(0xFFDCE4EE)

fun pastelColorForCategory(categoryName: String): Color {
    return when (categoryName.trim().lowercase()) {
        "static" -> PastelStatic
        "work", "meetings", "meeting", "business", "office" -> PastelBlue
        "personal", "home", "family", "errands", "chore" -> PastelPink
        "health", "fitness", "wellness", "gym", "workout", "medical" -> PastelGreen
        "finance", "bills", "shopping", "money", "payments" -> PastelYellow
        "study", "learning", "school", "reading", "focus" -> PastelRosePink
        else -> {
            val palette = listOf(PastelBlue, PastelPink, PastelYellow, PastelGreen, PastelRosePink)
            val idx = kotlin.math.abs(categoryName.lowercase().hashCode()) % palette.size
            palette[idx]
        }
    }
}
