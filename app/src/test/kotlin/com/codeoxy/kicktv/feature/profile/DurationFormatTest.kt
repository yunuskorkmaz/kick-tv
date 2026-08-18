package com.codeoxy.kicktv.feature.profile

import org.junit.Assert.assertEquals
import org.junit.Test

class DurationFormatTest {

    @Test
    fun `stays in minutes and seconds below an hour`() {
        assertEquals("0:07", formatDuration(7))
        assertEquals("1:00", formatDuration(60))
        assertEquals("59:59", formatDuration(3599))
    }

    @Test
    fun `switches to hours once a broadcast passes sixty minutes`() {
        assertEquals("1:00:00", formatDuration(3600))
        assertEquals("3:05:23", formatDuration(11123))
    }

    @Test
    fun `pads minutes so the hours form stays aligned`() {
        assertEquals("2:04:09", formatDuration(2 * 3600 + 4 * 60 + 9))
    }

    @Test
    fun `handles long broadcasts without rolling over`() {
        assertEquals("13:20:00", formatDuration(48000))
    }

    @Test
    fun `treats a missing or negative duration as zero`() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:00", formatDuration(-5))
    }
}
