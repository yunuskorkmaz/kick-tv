package com.codeoxy.kicktv.feature.player

import org.junit.Assert.assertEquals
import org.junit.Test

class SleepTimerTest {

    @Test
    fun `menu lists the durations a viewer can pick`() {
        assertEquals(
            listOf("Kapalı", "30 dk", "60 dk", "90 dk", "120 dk"),
            SleepDuration.entries.map { it.menuLabel() },
        )
    }

    @Test
    fun `remaining time rounds up to the next minute and never shows zero`() {
        assertEquals("30 dk", formatSleepMinutes(30 * 60_000L))
        assertEquals("29 dk", formatSleepMinutes(29 * 60_000L))
        assertEquals("2 dk", formatSleepMinutes(60_001L))
        assertEquals("1 dk", formatSleepMinutes(60_000L))
        assertEquals("1 dk", formatSleepMinutes(1L))
    }
}
