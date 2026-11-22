package com.cutroom.studio

import com.cutroom.studio.core.recording.RecordingConfig
import com.cutroom.studio.core.recording.RecordingResolution
import com.cutroom.studio.core.recording.ScreenRecordService
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingConfigTest {
    @Test
    fun portraitAndLandscapeDimensionsSwapCorrectly() {
        val portrait = RecordingConfig(resolution = RecordingResolution.FHD_1080, isLandscape = false)
        val landscape = RecordingConfig(resolution = RecordingResolution.FHD_1080, isLandscape = true)
        assertEquals(1080, portrait.width)
        assertEquals(1920, portrait.height)
        assertEquals(1920, landscape.width)
        assertEquals(1080, landscape.height)
    }

    @Test
    fun durationFormatsAsMinutesAndSeconds() {
        assertEquals("02:05", ScreenRecordService.formatDuration(125L))
    }
}
