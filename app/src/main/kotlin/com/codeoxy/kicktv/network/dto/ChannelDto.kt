package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class ChannelDto(
    val slug: String = "",
    val playback_url: String? = null,
    val followers_count: Int = 0,
    val user: ChannelUserDto? = null,
    val banner_image: BannerImageDto? = null,
    val livestream: LivestreamStatusDto? = null,
)

@Serializable
data class ChannelUserDto(
    val username: String = "",
    val profile_pic: String? = null,
)

@Serializable
data class BannerImageDto(
    val url: String? = null,
)

@Serializable
data class LivestreamStatusDto(
    val is_live: Boolean = false,
    val viewer_count: Int = 0,
    val session_title: String? = null,
)
