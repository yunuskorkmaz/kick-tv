package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class ChannelClipsResponse(
    val clips: List<ClipDto> = emptyList(),
    val nextCursor: String? = null,
)

/** GET api/v2/clips/{clip} — same clip payload, wrapped. */
@Serializable
data class SingleClipResponse(
    val clip: ClipDto? = null,
)

// Undocumented endpoint — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash.
@Serializable
data class ClipDto(
    val id: String = "",
    val title: String? = null,
    val thumbnail_url: String? = null,
    val clip_url: String? = null,
    val video_url: String? = null,
    val duration: Int = 0,
    val view_count: Int = 0,
    val created_at: String? = null,
)
