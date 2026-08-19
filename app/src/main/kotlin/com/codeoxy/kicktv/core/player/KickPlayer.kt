package com.codeoxy.kicktv.core.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory

/**
 * The one way this app builds a player. Three screens used to each construct
 * their own, which is how the audio attributes ended up copied three times
 * and how the HTTP stack ended up different from the one everything else on
 * Kick's CDN goes through.
 *
 * [httpDataSourceFactory] is the CDN client: hotlink headers, and tolerance
 * for the stale OCSP staple that Kick's CDN serves to a box whose clock has
 * drifted. Media3's own stack rejects that chain, so a drifted clock meant
 * pictures loaded and video never started.
 *
 * No minimum video size is set: flooring ABR takes away the player's only
 * way to cope with a slow network or a struggling decoder (see 0004). A
 * *maximum* is a different matter — see [applyMaxVideoHeight].
 */
fun buildKickPlayer(
    context: Context,
    httpDataSourceFactory: HttpDataSource.Factory,
): ExoPlayer = ExoPlayer.Builder(context)
    .setMediaSourceFactory(
        DefaultMediaSourceFactory(DefaultDataSource.Factory(context, httpDataSourceFactory)),
    )
    .build()
    .apply {
        // Other apps and the TV's assistant share this speaker: without
        // asking for audio focus we would talk over them and they over us.
        // Media3 pauses and resumes us as focus moves.
        setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .setUsage(C.USAGE_MEDIA)
                .build(),
            /* handleAudioFocus = */ true,
        )
        // Losing the audio route pauses rather than carrying on out loud.
        setHandleAudioBecomingNoisy(true)
    }

/**
 * Caps the resolution the player may choose. Null lets it choose freely.
 *
 * Applied as a ceiling rather than a fixed track: everything below the cap
 * stays available, so a box told "no more than 720p" can still drop to 480p
 * when the network asks it to.
 */
fun ExoPlayer.applyMaxVideoHeight(maxHeight: Int?) {
    trackSelectionParameters = trackSelectionParameters.buildUpon().apply {
        if (maxHeight == null) {
            clearVideoSizeConstraints()
        } else {
            setMaxVideoSize(Int.MAX_VALUE, maxHeight)
        }
    }.build()
}
