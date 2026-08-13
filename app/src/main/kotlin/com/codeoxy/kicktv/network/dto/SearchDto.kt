package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

// Undocumented endpoint — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash.

/** GET /api/search?searched_word= — channel search. */
@Serializable
data class SearchResponse(
    val channels: List<SearchChannelDto> = emptyList(),
)

@Serializable
data class SearchChannelDto(
    val slug: String? = null,
    val is_live: Boolean = false,
    val viewer_count: Int = 0,
    val followers_count: Int = 0,
    val user: ChannelUserDto? = null,
)
