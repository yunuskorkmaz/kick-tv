package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ChannelDto(
    // Numeric id: the past-broadcast list is keyed on it, not on the slug.
    val id: Int = 0,
    val slug: String = "",
    val playback_url: String? = null,
    // Kick returns this one key in camelCase while the rest of the payload is snake_case.
    @SerialName("followersCount") val followers_count: Int = 0,
    val user: ChannelUserDto? = null,
    val banner_image: BannerImageDto? = null,
    val livestream: LivestreamStatusDto? = null,
)

@Serializable
data class ChannelUserDto(
    val username: String = "",
    // Kick uses a different key per endpoint. Each name is its own property
    // so the featured feed's lowercase `profilepic` cannot be dropped.
    val profile_pic: String? = null,
    val profilePic: String? = null,
    val profilepic: String? = null,
) {
    val avatarUrl: String?
        get() = sequenceOf(profile_pic, profilePic, profilepic)
            .firstOrNull { !it.isNullOrBlank() }
}

@Serializable
data class BannerImageDto(
    val url: String? = null,
)

@Serializable
data class LivestreamStatusDto(
    val is_live: Boolean = false,
    val viewer_count: Int = 0,
    val session_title: String? = null,
    // Same shape as the featured feed's, and the same reason for taking only
    // the first: a stream is filed under one thing at a time as far as anyone
    // watching is concerned.
    val categories: List<CategoryDto> = emptyList(),
)
