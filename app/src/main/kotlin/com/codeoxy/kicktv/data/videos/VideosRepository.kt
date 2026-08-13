package com.codeoxy.kicktv.data.videos

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.PreviousLivestreamDto
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

data class Video(
    val uuid: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val views: Int,
)

/** A VOD resolved far enough to hand to the player. */
data class VideoSource(
    val uuid: String,
    val title: String,
    val hlsUrl: String,
)

class VideosRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Returns null on failure — the "Geçmiş Yayınlar" (VOD) tab is optional
     * profile content; per the design spec it's hidden when the
     * undocumented endpoint breaks, same treatment as clips.
     *
     * Reads the channel payload's `previous_livestreams`: the standalone
     * api/v2/channels/{channel}/videos/latest path 404s (verified live
     * 2026-08-13), so this is the working source.
     */
    suspend fun getLatestVideos(channel: String): List<Video>? = try {
        webApi.getChannel(channel).previous_livestreams.mapNotNull { it.toDomain() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("VideosRepository", "Failed to load videos for $channel", e)
        null
    }

    /**
     * Resolves a VOD's HLS master playlist. Returns null on failure so the
     * player screen can show a retry instead of crashing.
     */
    suspend fun getVideoSource(uuid: String): VideoSource? = try {
        val detail = webApi.getVideoDetail(uuid)
        detail.source?.let { source ->
            VideoSource(
                uuid = detail.uuid.ifEmpty { uuid },
                title = detail.livestream?.session_title?.takeIf { it.isNotBlank() } ?: "Geçmiş yayın",
                hlsUrl = source,
            )
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("VideosRepository", "Failed to resolve VOD source for $uuid", e)
        null
    }
}

private fun PreviousLivestreamDto.toDomain(): Video? {
    val uuid = video?.uuid ?: return null
    return Video(
        uuid = uuid,
        title = session_title?.takeIf { it.isNotBlank() } ?: "Geçmiş yayın",
        thumbnailUrl = thumbnail?.src,
        // The payload reports milliseconds; the UI works in seconds.
        durationSeconds = (duration / 1000).toInt(),
        views = views,
    )
}
