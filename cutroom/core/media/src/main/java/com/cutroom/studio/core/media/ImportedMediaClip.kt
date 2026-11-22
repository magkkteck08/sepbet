package com.cutroom.studio.core.media

import android.net.Uri
import java.util.Locale
import java.util.UUID

enum class MediaKind { VIDEO, IMAGE, AUDIO }

data class ImportedMediaClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val width: Int = 0,
    val height: Int = 0,
    val kind: MediaKind = MediaKind.VIDEO
)

object TimecodeFormatter {
    fun formatMs(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalSeconds = safe / 1000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        val tenths = (safe % 1000L) / 100L
        return String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }
}
