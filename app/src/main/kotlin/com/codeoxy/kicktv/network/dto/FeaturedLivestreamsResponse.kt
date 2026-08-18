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

// The category embedded in a livestream entry. The slug is what the category
// grid filters on; the name is what the card shows.
@Serializable
data class CategoryDto(
    val name: String = "",
    val slug: String? = null,
)

@Serializable
data class ChannelSummaryDto(
    val slug: String? = null,
    val user: ChannelUserDto? = null,
)
