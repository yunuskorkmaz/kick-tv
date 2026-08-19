package com.codeoxy.kicktv.feature.profile

private const val SECONDS_PER_HOUR = 3600
private const val SECONDS_PER_MINUTE = 60

/**
 * `m:ss` — for clips, which are seconds long.
 *
 * Recordings use [formatRecordingDuration] instead: seconds are noise on
 * something that runs for hours, and "45:23" on a three-hour list reads as
 * ambiguous — minutes and seconds, or hours and minutes?
 */
internal fun formatDuration(totalSeconds: Int): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    val hours = seconds / SECONDS_PER_HOUR
    val minutes = (seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val remainder = seconds % SECONDS_PER_MINUTE
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, remainder)
    } else {
        "%d:%02d".format(minutes, remainder)
    }
}

/**
 * `hh:mm:ss` for a past broadcast, every field padded.
 *
 * The padding is the point: an unpadded "45:23" on a list where entries run
 * for hours could be minutes and seconds or hours and minutes, and the
 * viewer has to guess which. Three fixed fields never ask.
 */
internal fun formatRecordingDuration(totalSeconds: Int): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d:%02d".format(
        seconds / SECONDS_PER_HOUR,
        (seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE,
        seconds % SECONDS_PER_MINUTE,
    )
}
