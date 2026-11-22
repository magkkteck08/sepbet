package com.cutroom.studio

import com.cutroom.studio.core.media.TimelineClip
import com.cutroom.studio.core.media.TimelineEditorEngine
import com.cutroom.studio.core.media.TimelineHistory
import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineEditorEngineTest {
    private fun sampleClip(name: String, durationMs: Long = 10_000L) = TimelineClip(
        uri = "content://cutroom/test/$name",
        displayName = name,
        sourceDurationMs = durationMs
    )

    @Test
    fun splitAndTrimPreserveNonDestructiveBounds() {
        val initial = listOf(sampleClip("Demo.mp4", 10_000L))
        val split = TimelineEditorEngine.splitAtPlayhead(initial, 0, 4_000L)
        assertEquals(2, split.size)
        assertEquals(4_000L, split[0].effectiveDurationMs)
        assertEquals(6_000L, split[1].effectiveDurationMs)

        val trimmed = TimelineEditorEngine.trimStartToPlayhead(split, 1, 1_500L)
        assertEquals(5_500L, trimmed[1].trimStartMs)
        assertEquals(4_500L, trimmed[1].effectiveDurationMs)
    }

    @Test
    fun duplicateDeleteReorderAndHistoryWork() {
        val history = TimelineHistory<List<TimelineClip>>()
        val c1 = listOf(sampleClip("A.mp4"))
        history.record(c1)
        val c2 = TimelineEditorEngine.duplicateClip(c1, 0)
        assertEquals(2, c2.size)
        val moved = TimelineEditorEngine.moveClip(c2, 1, 0)
        assertEquals(c2[1].id, moved[0].id)
        val undone = history.undo(moved)!!
        assertEquals(1, undone.size)
    }
}
