package com.codeoxy.kicktv.feature.vod

/**
 * Accelerating seek step for the VOD player: a single press jumps 10s, and
 * pressing again without pausing grows the step 10 → 30 → 60 → 120s. After
 * [RESET_AFTER_MS] of quiet the step falls back to 10s.
 *
 * Kept as a plain class (no Compose or player types) so the step schedule
 * can be unit-tested directly.
 */
class ProgressiveSeek(private val nowMs: () -> Long) {

    private var stepIndex = -1
    private var lastPressAtMs = 0L
    private var lastDirection = 0

    /**
     * Advances the accelerating step and returns how far to seek, in
     * seconds. [direction] is +1 forward or -1 backward; reversing
     * direction restarts the acceleration (confirmed decision — the spec
     * leaves it open), since reversing is usually a "went too far, nudge
     * back" correction and jumping back 60s would overshoot again.
     */
    fun nextSeekSeconds(direction: Int): Int {
        val now = nowMs()
        val continuesRun = stepIndex >= 0 &&
            now - lastPressAtMs <= RESET_AFTER_MS &&
            direction == lastDirection

        stepIndex = if (continuesRun) (stepIndex + 1).coerceAtMost(STEPS.lastIndex) else 0
        lastPressAtMs = now
        lastDirection = direction
        return STEPS[stepIndex] * direction
    }

    /** Current step size in seconds, for the on-screen indicator. */
    fun currentStepSeconds(): Int = STEPS[stepIndex.coerceAtLeast(0)]

    fun reset() {
        stepIndex = -1
        lastPressAtMs = 0L
        lastDirection = 0
    }

    companion object {
        val STEPS = listOf(10, 30, 60, 120)
        const val RESET_AFTER_MS = 1_500L
    }
}

/**
 * Clamps a seek target to the media bounds. Seeking past the end strands
 * the player at a position it can never buffer; seeking before zero throws.
 * A non-positive [durationMs] means the duration isn't known yet (live-ish
 * or still preparing), in which case only the lower bound applies.
 */
fun clampSeekTarget(targetMs: Long, durationMs: Long): Long =
    if (durationMs > 0) targetMs.coerceIn(0L, durationMs) else targetMs.coerceAtLeast(0L)
