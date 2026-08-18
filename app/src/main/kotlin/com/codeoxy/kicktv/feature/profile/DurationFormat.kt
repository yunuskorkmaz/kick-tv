package com.codeoxy.kicktv.feature.profile

private const val SECONDS_PER_HOUR = 3600
private const val SECONDS_PER_MINUTE = 60

/**
 * `h:mm:ss` once a recording passes an hour, `m:ss` below it.
 *
 * Past broadcasts run for hours, and a minutes-only clock renders a three
 * hour stream as "185:23" — a number the viewer has to do arithmetic on.
 * Clips stay in `m:ss` because an hours field would be zero on every one.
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
