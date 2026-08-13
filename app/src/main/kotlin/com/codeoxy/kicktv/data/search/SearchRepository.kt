package com.codeoxy.kicktv.data.search

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.SearchChannelDto
import javax.inject.Inject

data class SearchResult(
    val slug: String,
    val username: String,
    val avatarUrl: String?,
    val isLive: Boolean,
    val followersCount: Int,
)

class SearchRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Throws on failure — search is the primary content of its own screen,
     * so the ViewModel maps the exception to UiState.Error and the screen
     * shows a retry UI.
     */
    suspend fun search(query: String): List<SearchResult> =
        webApi.search(query).channels.mapNotNull { it.toDomain() }
}

// A result without a slug can't be opened — drop it instead of crashing.
private fun SearchChannelDto.toDomain(): SearchResult? {
    val slug = slug ?: return null
    return SearchResult(
        slug = slug,
        username = user?.username ?: slug,
        avatarUrl = user?.profilePic,
        isLive = isLive,
        followersCount = followersCount,
    )
}
