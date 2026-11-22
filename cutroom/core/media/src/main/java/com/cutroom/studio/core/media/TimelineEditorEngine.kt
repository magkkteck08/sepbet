package com.cutroom.studio.core.media

import java.util.UUID

data class TimelineClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: String,
    val displayName: String,
    val sourceDurationMs: Long,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long = sourceDurationMs,
    val width: Int = 0,
    val height: Int = 0,
    val kind: MediaKind = MediaKind.VIDEO
) {
    val effectiveDurationMs: Long
        get() = (trimEndMs - trimStartMs).coerceAtLeast(MIN_CLIP_DURATION_MS)

    companion object {
        const val MIN_CLIP_DURATION_MS = 500L

        fun fromImported(clip: ImportedMediaClip): TimelineClip = TimelineClip(
            id = clip.id,
            uri = clip.uri.toString(),
            displayName = clip.displayName,
            sourceDurationMs = clip.durationMs.coerceAtLeast(MIN_CLIP_DURATION_MS),
            trimStartMs = 0L,
            trimEndMs = clip.durationMs.coerceAtLeast(MIN_CLIP_DURATION_MS),
            width = clip.width,
            height = clip.height,
            kind = clip.kind
        )
    }
}

object TimelineEditorEngine {
    fun trimStartToPlayhead(clips: List<TimelineClip>, index: Int, playheadOffsetMs: Long): List<TimelineClip> {
        if (index !in clips.indices) return clips
        val clip = clips[index]
        val newStart = (clip.trimStartMs + playheadOffsetMs).coerceIn(0L, clip.trimEndMs - TimelineClip.MIN_CLIP_DURATION_MS)
        if (newStart == clip.trimStartMs) return clips
        return clips.toMutableList().apply { this[index] = clip.copy(trimStartMs = newStart) }
    }

    fun trimEndToPlayhead(clips: List<TimelineClip>, index: Int, playheadOffsetMs: Long): List<TimelineClip> {
        if (index !in clips.indices) return clips
        val clip = clips[index]
        val newEnd = (clip.trimStartMs + playheadOffsetMs).coerceIn(clip.trimStartMs + TimelineClip.MIN_CLIP_DURATION_MS, clip.sourceDurationMs)
        if (newEnd == clip.trimEndMs) return clips
        return clips.toMutableList().apply { this[index] = clip.copy(trimEndMs = newEnd) }
    }

    fun splitAtPlayhead(clips: List<TimelineClip>, index: Int, playheadOffsetMs: Long): List<TimelineClip> {
        if (index !in clips.indices) return clips
        val clip = clips[index]
        val splitPoint = clip.trimStartMs + playheadOffsetMs
        if (splitPoint - clip.trimStartMs < TimelineClip.MIN_CLIP_DURATION_MS) return clips
        if (clip.trimEndMs - splitPoint < TimelineClip.MIN_CLIP_DURATION_MS) return clips
        val left = clip.copy(trimEndMs = splitPoint)
        val right = clip.copy(id = UUID.randomUUID().toString(), trimStartMs = splitPoint)
        return clips.toMutableList().apply {
            this[index] = left
            add(index + 1, right)
        }
    }

    fun duplicateClip(clips: List<TimelineClip>, index: Int): List<TimelineClip> {
        if (index !in clips.indices) return clips
        val copy = clips[index].copy(id = UUID.randomUUID().toString())
        return clips.toMutableList().apply { add(index + 1, copy) }
    }

    fun deleteClip(clips: List<TimelineClip>, index: Int): List<TimelineClip> {
        if (index !in clips.indices) return clips
        return clips.toMutableList().apply { removeAt(index) }
    }

    fun moveClip(clips: List<TimelineClip>, fromIndex: Int, toIndex: Int): List<TimelineClip> {
        if (fromIndex !in clips.indices || toIndex !in clips.indices || fromIndex == toIndex) return clips
        return clips.toMutableList().apply {
            val item = removeAt(fromIndex)
            add(toIndex, item)
        }
    }
}

class TimelineHistory<T>(private val maxDepth: Int = 30) {
    private val undoStack = ArrayDeque<T>()
    private val redoStack = ArrayDeque<T>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun record(previousState: T) {
        undoStack.addLast(previousState)
        if (undoStack.size > maxDepth) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(currentState: T): T? {
        if (undoStack.isEmpty()) return null
        redoStack.addLast(currentState)
        return undoStack.removeLast()
    }

    fun redo(currentState: T): T? {
        if (redoStack.isEmpty()) return null
        undoStack.addLast(currentState)
        return redoStack.removeLast()
    }
}
