package com.cutroom.studio.core.media

import java.util.UUID

enum class TextFontFamily(val label: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONO("Mono"),
    CONDENSED("Condensed");

    fun next(): TextFontFamily = entries[(ordinal + 1) % entries.size]
}

enum class TextStylePreset(val label: String, val textColor: Int, val bgColor: Int, val isItalic: Boolean = false) {
    MINIMAL_WHITE("Minimal", 0xFFFFFFFF.toInt(), 0x00000000),
    DARK_GLASS("Dark Glass", 0xFFFFFFFF.toInt(), 0xB3101012.toInt()),
    GOLD_TAG("Gold Tag", 0xFF111111.toInt(), 0xFFD4A24C.toInt()),
    BOLD_HOOK("Hook", 0xFF111111.toInt(), 0xFFFFD54F.toInt()),
    WHITE_CARD("White Card", 0xFF111111.toInt(), 0xEBFFFFFF.toInt()),
    EDITORIAL("Editorial", 0xFFF5E6C8.toInt(), 0x00000000, isItalic = true);

    fun next(): TextStylePreset = entries[(ordinal + 1) % entries.size]
}

data class TextOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val startMs: Long = 0L,
    val durationMs: Long = 3_000L,
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.78f,
    val style: TextStylePreset = TextStylePreset.DARK_GLASS,
    val fontFamily: TextFontFamily = TextFontFamily.SANS,
    val fontSizeSp: Float = 16f,
    val rotationDeg: Float = 0f
) {
    val endMs: Long get() = startMs + durationMs
    fun isVisibleAt(playheadMs: Long): Boolean = playheadMs in startMs..endMs
}
