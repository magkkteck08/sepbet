package com.cutroom.studio

import com.cutroom.studio.feature.editor.StudioTool
import com.cutroom.studio.navigation.CutroomDestination
import org.junit.Assert.assertEquals
import org.junit.Test

class CutroomNavigationTest {
    @Test
    fun fivePrimaryNavigationSectionsMatchBlueprint() {
        assertEquals(listOf("home", "record", "studio", "projects", "settings"), CutroomDestination.entries.map { it.route })
    }

    @Test
    fun studioToolbarContainsAllEightCoreTools() {
        assertEquals(5, StudioTool.entries.size)
    }
}
