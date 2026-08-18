package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
data class ChannelDto(
    val slug: String = "",
    val playback_url: String? = null,
    // Kick returns this one key in camelCase while the rest of the payload is snake_case.
    @SerialName("followersCount") val followers_count: Int = 0,
    val user: ChannelUserDto? = null,
    val banner_image: BannerImageDto? = null,
    val livestream: LivestreamStatusDto? = null,
    // Past broadcasts (VODs) ride along on the channel payload — there is no
    // working standalone VOD-list endpoint (verified 2026-08-13).
    val previous_livestreams: List<PreviousLivestreamDto> = emptyList(),
)

@Serializable
data class ChannelUserDto(
    val username: String = "",
    // Channel detail (`/api/v1/channels/{slug}`) sends snake_case; the
    // featured-livestreams feed sends the same value as `profilePic`, same
    // camelCase split as search. JsonNames lets one field accept both.
    @OptIn(ExperimentalSerializationApi::class)
    @JsonNames("profilePic")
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
