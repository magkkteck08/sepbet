package com.cutroom.studio.core.design

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object CutroomColors {
    val CharcoalBackground = Color(0xFF121214)
    val CharcoalSurface = Color(0xFF1A1A1E)
    val CanvasBlack = Color(0xFF000000)
    val AccentGold = Color(0xFFD4A24C)
    val TextPrimary = Color(0xFFF4F4F6)
    val TextSecondary = Color(0xFFA1A1AA)
}

private val CutroomDarkScheme = darkColorScheme(
    primary = CutroomColors.AccentGold,
    background = CutroomColors.CharcoalBackground,
    surface = CutroomColors.CharcoalSurface,
    onPrimary = CutroomColors.CanvasBlack,
    onBackground = CutroomColors.TextPrimary,
    onSurface = CutroomColors.TextPrimary
)

@Composable
fun CutroomTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CutroomDarkScheme, content = content)
}
