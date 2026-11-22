package com.cutroom.studio.core.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns

object MediaMetadataHelper {
    fun inspect(context: Context, uri: Uri): ImportedMediaClip {
        val mime = context.contentResolver.getType(uri).orEmpty()
        val kind = when {
            mime.startsWith("image/") -> MediaKind.IMAGE
            mime.startsWith("audio/") -> MediaKind.AUDIO
            else -> MediaKind.VIDEO
        }
        val name = queryDisplayName(context, uri) ?: uri.lastPathSegment ?: "Clip"
        if (kind == MediaKind.IMAGE) {
            return ImportedMediaClip(uri = uri, displayName = name, durationMs = 3_000L, kind = kind)
        }
        var durationMs = 0L
        var width = 0
        var height = 0
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
        } catch (_: Throwable) {
        } finally {
            runCatching { retriever.release() }
        }
        return ImportedMediaClip(
            uri = uri,
            displayName = name,
            durationMs = durationMs.coerceAtLeast(1_000L),
            width = width,
            height = height,
            kind = kind
        )
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }
}
