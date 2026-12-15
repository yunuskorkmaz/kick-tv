package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Undocumented endpoints — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash.

/**
 * GET web.kick.com/api/v1/channels/{channel_id}/videos — the channel's past
 * broadcasts (VODs). Replaces kick.com/api/v2/channels/{slug}/videos, whose
 * older entries carry uuids the playback endpoint answers 404 for (measured
 * 2026-12-15: 16 of 19). `duration` is seconds here; the old list used
 * milliseconds.
 */
@Serializable
data class ChannelVideosResponse(
    val data: List<ChannelVideoDto> = emptyList(),
)

@Serializable
data class ChannelVideoDto(
    val id: String = "",
    val title: String? = null,
    val duration: Long = 0,
    val thumbnail: ThumbnailDto? = null,
)

/**
 * POST web.kick.com/api/v1/stream/{uuid}/playback — body. What the web player
 * sends. Every field is given explicitly rather than defaulted: the app's
 * `Json` does not encode defaults, so a defaulted `non_personalised_ads` would
 * silently drop out of the body.
 */
@Serializable
data class VodPlaybackRequestDto(
    val video_player: JsonObject,
    val video_session: JsonObject,
    val user_session: JsonObject,
)

fun vodPlaybackRequest() = VodPlaybackRequestDto(
    video_player = JsonObject(mapOf("player" to JsonObject(emptyMap()))),
    video_session = JsonObject(emptyMap()),
    user_session = JsonObject(mapOf("non_personalised_ads" to JsonPrimitive(true))),
)

/**
 * The playback answer. `playback_url.vod` is the HLS master; it is empty for
 * a subscribers-only recording. The master carries a short-lived token, so it
 * is fetched right before playing and never stored. The title rides along in
 * `video_session.video_title`.
 */
@Serializable
data class VodPlaybackDto(
    val playback_url: VodPlaybackUrlsDto? = null,
    val video_session: VodSessionDto? = null,
)

@Serializable
data class VodPlaybackUrlsDto(
    val vod: String? = null,
)

@Serializable
data class VodSessionDto(
    val video_title: String? = null,
)
