package com.codeoxy.kicktv.data.videos

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.LatestVideoDto
import javax.inject.Inject

data class Video(
    val uuid: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSeconds: Int,
    val views: Int,
)

class VideosRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Returns null on failure — the "Geçmiş Yayınlar" (VOD) tab is optional
     * profile content; per the design spec it's hidden when the
     * undocumented endpoint breaks, same treatment as clips.
     */
    suspend fun getLatestVideos(channel: String): List<Video>? = try {
        webApi.getLatestVideos(channel).mapNotNull { it.toDomain() }
    } catch (e: Exception) {
        Log.w("VideosRepository", "Failed to load videos for $channel", e)
        null
    }
}

private fun LatestVideoDto.toDomain(): Video? {
    if (uuid.isEmpty()) return null
    return Video(
        uuid = uuid,
        title = session_title?.takeIf { it.isNotBlank() } ?: "Yayın",
        thumbnailUrl = thumbnail?.src,
        durationSeconds = duration,
        views = views,
    )
}
