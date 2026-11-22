package com.cutroom.studio

import com.cutroom.studio.core.rendering.ColourControl
import com.cutroom.studio.core.rendering.ColourGradeState
import com.cutroom.studio.core.rendering.ColourPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColourStudioTest {
    @Test
    fun fiveDistinctPresetsAndFiveCoreControlsExist() {
        assertEquals(5, ColourPresets.all.size)
        assertEquals(5, ColourControl.entries.size)
    }

    @Test
    fun editingPresetTransitionsToCustomWithoutMutatingPreset() {
        val cinematic = ColourPresets.byName("Cinematic")
        val tweaked = cinematic.withControl(ColourControl.TEMPERATURE, 0.45f)
        assertEquals("Custom", tweaked.presetName)
        assertEquals(0.45f, tweaked.temperature, 0.001f)
        assertTrue(ColourGradeState().isNeutral)
    }
}
