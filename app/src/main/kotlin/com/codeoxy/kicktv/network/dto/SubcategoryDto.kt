package com.codeoxy.kicktv.network.dto

import kotlinx.serialization.Serializable

/**
 * GET /api/v1/subcategories — Laravel-paginated list of browsable
 * categories (Valorant, Just Chatting, ...). Undocumented endpoint — every
 * field nullable/defaulted so a shape change degrades instead of crashing.
 */
@Serializable
data class SubcategoriesResponse(
    val current_page: Int = 1,
    val data: List<SubcategoryDto> = emptyList(),
    val next_page_url: String? = null,
)

@Serializable
data class SubcategoryDto(
    val id: Int = 0,
    val name: String? = null,
    val slug: String? = null,
    val viewers: Int = 0,
    val banner: BannerImageDto? = null,
)
