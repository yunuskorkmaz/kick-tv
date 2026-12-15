package com.codeoxy.kicktv.data.videos

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChannelVideoDto
import com.codeoxy.kicktv.network.dto.vodPlaybackRequest
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

data class Video(
    val uuid: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
)

/** A VOD resolved far enough to hand to the player. */
data class VideoSource(
    val uuid: String,
    val title: String,
    val hlsUrl: String,
)

/**
 * Why a VOD may not play is part of the answer: a recording only subscribers
 * can watch is not a failure to retry, and telling the viewer so is the point.
 */
sealed interface VideoSourceResult {
    data class Playable(val source: VideoSource) : VideoSourceResult

    /** Kick answered, but with no HLS address for this recording. */
    data object SubscribersOnly : VideoSourceResult

    /** The request or its parsing failed; worth a retry. */
    data object Failed : VideoSourceResult
}

class VideosRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Resolves a VOD's HLS master playlist. Never throws, so the player screen
     * can show a message and a retry instead of crashing. The address carries
     * a short-lived token — call this right before playing, do not keep it.
     */
    suspend fun getVideoSource(uuid: String): VideoSourceResult = try {
        val playback = webApi.getVodPlayback(uuid, vodPlaybackRequest())
        val hlsUrl = playback.playback_url?.vod?.takeIf { it.isNotBlank() }
        if (hlsUrl == null) {
            VideoSourceResult.SubscribersOnly
        } else {
            VideoSourceResult.Playable(
                VideoSource(
                    uuid = uuid,
                    title = playback.video_session?.video_title?.takeIf { it.isNotBlank() }
                        ?: DEFAULT_VIDEO_TITLE,
                    hlsUrl = hlsUrl,
                ),
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("VideosRepository", "Failed to resolve VOD source for $uuid", e)
        VideoSourceResult.Failed
    }
}

private const val DEFAULT_VIDEO_TITLE = "Geçmiş yayın"

/**
 * The mapping is internal rather than private because
 * [com.codeoxy.kicktv.data.channels.ChannelsRepository] owns the channel's
 * video list and maps it, instead of the profile fetching it twice.
 */
internal fun ChannelVideoDto.toVideo(): Video? {
    if (id.isBlank()) return null
    return Video(
        uuid = id,
        title = title?.takeIf { it.isNotBlank() } ?: DEFAULT_VIDEO_TITLE,
        thumbnailUrl = thumbnail?.src,
        durationSeconds = duration.toInt(),
    )
}
