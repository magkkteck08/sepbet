package com.cutroom.studio.core.media

import java.util.UUID

enum class OverlayPosition(val label: String) {
    TOP_LEFT("Top Left"),
    TOP_RIGHT("Top Right"),
    BOTTOM_LEFT("Bottom Left"),
    BOTTOM_RIGHT("Bottom Right"),
    CENTER("Center");

    fun next(): OverlayPosition {
        val all = entries
        return all[(ordinal + 1) % all.size]
    }
}

enum class OverlayAnimation(val label: String) {
    NONE("None"),
    FADE("Fade"),
    SUBTLE_ZOOM("Subtle Zoom")
}

data class ImageOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val displayName: String,
    val startMs: Long = 0L,
    val durationMs: Long = 4_000L,
    val scale: Float = 0.35f,
    val opacity: Float = 1.0f,
    val xFraction: Float = 0.78f,
    val yFraction: Float = 0.22f,
    val position: OverlayPosition = OverlayPosition.TOP_RIGHT,
    val animation: OverlayAnimation = OverlayAnimation.NONE
) {
    val endMs: Long get() = startMs + durationMs
    fun isVisibleAt(playheadMs: Long): Boolean = playheadMs in startMs..endMs
}

data class PipVideoOverlayItem(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val displayName: String,
    val startMs: Long = 0L,
    val durationMs: Long = 5_000L,
    val scale: Float = 0.32f,
    val position: OverlayPosition = OverlayPosition.BOTTOM_RIGHT,
    val isMuted: Boolean = true
) {
    val endMs: Long get() = startMs + durationMs
    fun isVisibleAt(playheadMs: Long): Boolean = playheadMs in startMs..endMs
}

object OverlayEngine {
    fun cycleScale(current: Float): Float = when {
        current < 0.30f -> 0.35f
        current < 0.45f -> 0.50f
        current < 0.65f -> 0.75f
        else -> 0.22f
    }

    fun computeAlpha(item: ImageOverlayItem, playheadMs: Long): Float {
        if (!item.isVisibleAt(playheadMs)) return 0f
        if (item.animation != OverlayAnimation.FADE) return item.opacity
        val fadeWindow = (item.durationMs / 4L).coerceIn(200L, 600L)
        val elapsed = playheadMs - item.startMs
        val remaining = item.endMs - playheadMs
        val factor = when {
            elapsed < fadeWindow -> elapsed.toFloat() / fadeWindow.toFloat()
            remaining < fadeWindow -> remaining.toFloat() / fadeWindow.toFloat()
            else -> 1f
        }.coerceIn(0f, 1f)
        return item.opacity * factor
    }

    fun computeZoomFactor(item: ImageOverlayItem, playheadMs: Long): Float {
        if (item.animation != OverlayAnimation.SUBTLE_ZOOM || !item.isVisibleAt(playheadMs)) return 1f
        val progress = ((playheadMs - item.startMs).toFloat() / item.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
        return 1.0f + (progress * 0.14f)
    }
}
