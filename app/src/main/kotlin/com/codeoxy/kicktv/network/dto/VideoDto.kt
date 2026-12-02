package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

// Undocumented endpoints — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash.

/**
 * An entry of GET api/v2/channels/{channel}/videos — the channel's past
 * broadcasts (VODs). The `previous_livestreams` list on the channel payload
 * that used to carry them is empty now (2026-12-02). `duration` is
 * milliseconds.
 */
@Serializable
data class PreviousLivestreamDto(
    val id: Int = 0,
    val session_title: String? = null,
    val created_at: String? = null,
    val duration: Long = 0,
    val views: Int = 0,
    val thumbnail: ThumbnailDto? = null,
    val video: VodVideoDto? = null,
)

@Serializable
data class VodVideoDto(
    val uuid: String? = null,
)

/** GET /api/v1/video/{uuid} — VOD playback source. */
@Serializable
data class VideoDetailDto(
    val id: Int = 0,
    val uuid: String = "",
    val views: Int = 0,
    val source: String? = null,
    val livestream: VideoLivestreamDto? = null,
)

@Serializable
data class VideoLivestreamDto(
    val session_title: String? = null,
    val duration: Int = 0,
    val thumbnail: String? = null,
    val channel: ChannelSummaryDto? = null,
    val categories: List<CategoryDto> = emptyList(),
)
