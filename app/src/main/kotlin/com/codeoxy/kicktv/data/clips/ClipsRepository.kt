package com.codeoxy.kicktv.data.clips

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ClipDto
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

data class Clip(
    val id: String,
    val title: String,
    val thumbnailUrl: String?,
    val videoUrl: String?,
    val durationSeconds: Int,
    val viewCount: Int,
)

data class ClipsPage(
    val clips: List<Clip>,
    val nextCursor: String?,
)

class ClipsRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Returns null on failure — clips are an optional profile tab; per the
     * design spec the tab is hidden when the undocumented endpoint breaks.
     */
    suspend fun getChannelClips(channel: String, cursor: String? = null): ClipsPage? = try {
        val response = webApi.getChannelClips(channel = channel, cursor = cursor)
        ClipsPage(
            clips = response.clips.mapNotNull { it.toDomain() },
            nextCursor = response.nextCursor,
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("ClipsRepository", "Failed to load clips for $channel", e)
        null
    }

    /**
     * Resolves a single clip for playback. Returns null on failure so the
     * player screen can offer a retry rather than crashing.
     *
     * The list response already carries a playable HLS url, so this is only
     * needed when opening a clip by id — but it keeps the player screen
     * self-contained, the same way the live and VOD players resolve their
     * own sources from a route argument.
     */
    suspend fun getClip(clipId: String): Clip? = try {
        webApi.getClip(clipId).clip?.toDomain()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("ClipsRepository", "Failed to load clip $clipId", e)
        null
    }
}

private fun ClipDto.toDomain(): Clip? {
    if (id.isEmpty()) return null
    return Clip(
        id = id,
        title = title.orEmpty(),
        thumbnailUrl = thumbnail_url,
        videoUrl = video_url ?: clip_url,
        durationSeconds = duration,
        viewCount = view_count,
    )
}
