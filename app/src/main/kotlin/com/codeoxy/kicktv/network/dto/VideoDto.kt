package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

// Undocumented endpoints — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash.

/**
 * An entry of `previous_livestreams` in GET api/v1/channels/{slug} — the
 * channel's past broadcasts (VODs). Verified live 2026-08-13: the separate
 * api/v2/channels/{channel}/videos/latest path 404s for both slug and id,
 * so this embedded list is the working source. `duration` is milliseconds.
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
