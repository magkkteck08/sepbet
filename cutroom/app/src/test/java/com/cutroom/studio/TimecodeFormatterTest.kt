package com.cutroom.studio

import com.cutroom.studio.core.media.TimecodeFormatter
import org.junit.Assert.assertEquals
import org.junit.Test

class TimecodeFormatterTest {
    @Test
    fun formatsMillisecondsToMinutesSecondsTenths() {
        assertEquals("00:00.0", TimecodeFormatter.formatMs(0L))
        assertEquals("01:05.4", TimecodeFormatter.formatMs(65_420L))
    }
}
