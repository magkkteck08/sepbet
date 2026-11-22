package com.cutroom.studio

import com.cutroom.studio.core.media.ImageOverlayItem
import com.cutroom.studio.core.media.OverlayAnimation
import com.cutroom.studio.core.media.OverlayEngine
import com.cutroom.studio.core.media.OverlayPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayEngineTest {
    @Test
    fun fadeAndZoomAnimateWithinOverlayWindow() {
        val item = ImageOverlayItem(
            uri = "content://cutroom/logo.png",
            displayName = "logo.png",
            startMs = 1_000L,
            durationMs = 4_000L,
            animation = OverlayAnimation.SUBTLE_ZOOM
        )
        assertTrue(item.isVisibleAt(2_500L))
        assertTrue(OverlayEngine.computeZoomFactor(item, 5_000L) > 1.1f)
        assertEquals(OverlayPosition.BOTTOM_LEFT, OverlayPosition.TOP_RIGHT.next())
    }
}
