package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class FeaturedLivestreamsResponse(
    val current_page: Int = 1,
    val data: List<LivestreamDto> = emptyList(),
    val next_page_url: String? = null,
)

@Serializable
data class LivestreamDto(
    val slug: String = "",
    val session_title: String = "",
    val viewer_count: Int = 0,
    val thumbnail: ThumbnailDto? = null,
    val categories: List<CategoryDto> = emptyList(),
    val channel: ChannelSummaryDto? = null,
)

@Serializable
data class ThumbnailDto(
    val src: String? = null,
)

// Serves both the embedded livestream category (name only) and the
// /api/v1/categories catalog payload. Undocumented endpoint — fields
// nullable/defaulted so a shape change degrades instead of crashing.
@Serializable
data class CategoryDto(
    val name: String = "",
    val slug: String? = null,
    val icon: String? = null,
    val viewers: Int = 0,
    val banner: BannerImageDto? = null,
)

@Serializable
data class ChannelSummaryDto(
    val slug: String? = null,
    val user: ChannelUserDto? = null,
)
