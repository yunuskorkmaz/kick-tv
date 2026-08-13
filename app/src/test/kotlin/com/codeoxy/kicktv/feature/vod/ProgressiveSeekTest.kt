package com.codeoxy.kicktv.feature.vod

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgressiveSeekTest {

    private var now = 0L
    private val seek = ProgressiveSeek(nowMs = { now })

    @Test
    fun `a single press seeks 10 seconds`() {
        assertEquals(10, seek.nextSeekSeconds(direction = 1))
    }

    @Test
    fun `consecutive presses accelerate 10 30 60 120`() {
        assertEquals(10, seek.nextSeekSeconds(1))
        now += 200
        assertEquals(30, seek.nextSeekSeconds(1))
        now += 200
        assertEquals(60, seek.nextSeekSeconds(1))
        now += 200
        assertEquals(120, seek.nextSeekSeconds(1))
    }

    @Test
    fun `the step caps at 120 seconds however long the run continues`() {
        repeat(4) { now += 200; seek.nextSeekSeconds(1) }
        now += 200
        assertEquals(120, seek.nextSeekSeconds(1))
        now += 200
        assertEquals(120, seek.nextSeekSeconds(1))
    }

    @Test
    fun `a pause longer than 1500ms resets the step back to 10`() {
        assertEquals(10, seek.nextSeekSeconds(1))
        now += 200
        assertEquals(30, seek.nextSeekSeconds(1))

        now += ProgressiveSeek.RESET_AFTER_MS + 1
        assertEquals(10, seek.nextSeekSeconds(1))
    }

    @Test
    fun `a pause of exactly 1500ms still counts as the same run`() {
        assertEquals(10, seek.nextSeekSeconds(1))
        now += ProgressiveSeek.RESET_AFTER_MS
        assertEquals(30, seek.nextSeekSeconds(1))
    }

    @Test
    fun `backward presses accelerate the same way and return negative seconds`() {
        assertEquals(-10, seek.nextSeekSeconds(-1))
        now += 200
        assertEquals(-30, seek.nextSeekSeconds(-1))
        now += 200
        assertEquals(-60, seek.nextSeekSeconds(-1))
    }

    @Test
    fun `reversing direction restarts the acceleration`() {
        assertEquals(10, seek.nextSeekSeconds(1))
        now += 200
        assertEquals(30, seek.nextSeekSeconds(1))

        now += 200
        // A direction change is a correction, not a continued scan.
        assertEquals(-10, seek.nextSeekSeconds(-1))
    }

    @Test
    fun `reset returns the next press to the first step`() {
        seek.nextSeekSeconds(1)
        now += 200
        seek.nextSeekSeconds(1)

        seek.reset()
        now += 200

        assertEquals(10, seek.nextSeekSeconds(1))
    }

    @Test
    fun `seek targets clamp to the media bounds`() {
        val durationMs = 60_000L

        assertEquals(0L, clampSeekTarget(-30_000L, durationMs))
        assertEquals(durationMs, clampSeekTarget(120_000L, durationMs))
        assertEquals(30_000L, clampSeekTarget(30_000L, durationMs))
    }

    @Test
    fun `an unknown duration still clamps the lower bound`() {
        assertEquals(0L, clampSeekTarget(-5_000L, durationMs = 0L))
        assertEquals(90_000L, clampSeekTarget(90_000L, durationMs = 0L))
    }

    @Test
    fun `currentStepSeconds reports the step the last press used`() {
        assertEquals(10, seek.currentStepSeconds())

        seek.nextSeekSeconds(1)
        assertEquals(10, seek.currentStepSeconds())

        now += 200
        seek.nextSeekSeconds(1)
        assertEquals(30, seek.currentStepSeconds())
    }
}
