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
 * `hh:mm` for a past broadcast, both fields always padded.
 *
 * A recording's length is read to decide whether there is time to watch it,
 * and for that the seconds are noise. Padding both fields is what makes the
 * unit unambiguous: "03:24" is three and a half hours and "00:45" is
 * three-quarters of one, where a bare "45:23" could be either.
 */
internal fun formatRecordingDuration(totalSeconds: Int): String {
    val seconds = totalSeconds.coerceAtLeast(0)
    return "%02d:%02d".format(seconds / SECONDS_PER_HOUR, (seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE)
}
