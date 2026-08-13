package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

// Undocumented endpoint — every field nullable/defaulted so a shape change
// degrades to missing data instead of a crash. Verified live 2026-08-13:
// GET /api/search?searched_word= returns {channels, categories, livestreams}
// — only `channels` is populated for a typical query; its `isLive` is
// camelCase (unlike most of the API) and there's no viewer count here.
@Serializable
data class SearchResponse(
    val channels: List<SearchChannelDto> = emptyList(),
)

@Serializable
data class SearchChannelDto(
    val slug: String? = null,
    val followersCount: Int = 0,
    val isLive: Boolean = false,
    val user: SearchUserDto? = null,
)

@Serializable
data class SearchUserDto(
    val username: String? = null,
    val profilePic: String? = null,
)
