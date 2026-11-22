package com.cutroom.studio.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object CutroomColors {
    val CharcoalBackground = Color(0xFF121214)
    val CharcoalSurface = Color(0xFF1A1A1E)
    val CharcoalElevated = Color(0xFF232329)
    val BorderSubtle = Color(0xFF2E2E36)
    val CanvasBlack = Color(0xFF000000)
    val AccentGold = Color(0xFFD4A24C)
    val AccentGoldMuted = Color(0x29D4A24C)
    val RecordRed = Color(0xFFE5484D)
    val RecordRedMuted = Color(0x29E5484D)
    val TrackVideo = Color(0xFF2B4C7E)
    val TrackOverlay = Color(0xFF3E4C6E)
    val TrackImage = Color(0xFF2D6A4F)
    val TrackText = Color(0xFF8A5A2B)
    val TrackAudio = Color(0xFF5A3D7A)
    val TextPrimary = Color(0xFFF4F4F6)
    val TextSecondary = Color(0xFFA1A1AA)
    val TextMuted = Color(0xFF71717A)
}

private val CutroomTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp, color = CutroomColors.TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = CutroomColors.TextPrimary),
    titleSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp, color = CutroomColors.TextSecondary),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = CutroomColors.TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = CutroomColors.TextSecondary),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp)
)

private val CutroomDarkScheme = darkColorScheme(
    primary = CutroomColors.AccentGold,
    onPrimary = CutroomColors.CanvasBlack,
    background = CutroomColors.CharcoalBackground,
    onBackground = CutroomColors.TextPrimary,
    surface = CutroomColors.CharcoalSurface,
    onSurface = CutroomColors.TextPrimary,
    surfaceVariant = CutroomColors.CharcoalElevated,
    onSurfaceVariant = CutroomColors.TextSecondary,
    outline = CutroomColors.BorderSubtle,
    error = CutroomColors.RecordRed
)

@Composable
fun CutroomTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = CutroomDarkScheme,
        typography = CutroomTypography,
        content = content
    )
}
