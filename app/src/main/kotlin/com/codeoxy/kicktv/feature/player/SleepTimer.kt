package com.codeoxy.kicktv.feature.player

/**
 * How long a live stream keeps the picture up before the television is
 * allowed to sleep. A live broadcast has no ending, and playback holds the
 * screen awake, so a stream left on at night stays on until someone walks
 * over. The choice is for this sitting — it is not a setting.
 */
enum class SleepDuration(val millis: Long) {
    OFF(0L),
    MINUTES_30(30 * 60_000L),
    MINUTES_60(60 * 60_000L),
    MINUTES_90(90 * 60_000L),
    MINUTES_120(120 * 60_000L),
    ;

    fun menuLabel(): String = when (this) {
        OFF -> "Kapalı"
        MINUTES_30 -> "30 dk"
        MINUTES_60 -> "60 dk"
        MINUTES_90 -> "90 dk"
        MINUTES_120 -> "120 dk"
    }
}

data class SleepTimerState(
    val duration: SleepDuration = SleepDuration.OFF,
    val remainingMs: Long = 0L,
    val elapsed: Boolean = false,
) {
    /** Counting down. The corner chip and the lit sleep icon both read this. */
    val isArmed: Boolean get() = duration != SleepDuration.OFF && !elapsed
}

/**
 * Whole minutes, rounded up. The chip would otherwise flash "0 dk" in the
 * last moments before the picture stops.
 */
fun formatSleepMinutes(remainingMs: Long): String {
    val minutes = ((remainingMs + 59_999L) / 60_000L).coerceAtLeast(1L)
    return "$minutes dk"
}
