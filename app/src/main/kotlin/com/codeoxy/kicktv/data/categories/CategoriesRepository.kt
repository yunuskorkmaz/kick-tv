package com.codeoxy.kicktv.data.categories

import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.data.channels.toDomain
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.SubcategoryDto
import javax.inject.Inject

data class Category(
    val slug: String,
    val name: String,
    val coverUrl: String?,
    val totalViewers: Int,
)

data class CategoriesPage(
    val categories: List<Category>,
    val hasNextPage: Boolean,
)

data class CategoryLivestreamsPage(
    val channels: List<LiveChannel>,
    val hasNextPage: Boolean,
)

class CategoriesRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Throws on failure — the category grid is a primary screen, so the
     * ViewModel maps the exception to UiState.Error and the screen shows a
     * retry UI.
     */
    suspend fun getSubcategories(page: Int): CategoriesPage {
        val response = webApi.getSubcategories(page = page)
        return CategoriesPage(
            categories = response.data.mapNotNull { it.toDomain() },
            hasNextPage = response.next_page_url != null,
        )
    }

    /**
     * Throws on failure — same primary-content contract as [getSubcategories].
     * Reuses the featured-livestreams feed filtered by subcategory slug; no
     * separate category-detail-with-livestreams endpoint exists.
     */
    suspend fun getCategoryLivestreams(slug: String, page: Int): CategoryLivestreamsPage {
        val response = webApi.getCategoryLivestreams(subcategory = slug, page = page)
        return CategoryLivestreamsPage(
            channels = response.data.map { it.toDomain() },
            hasNextPage = response.next_page_url != null,
        )
    }
}

// A category without a slug can't be opened — drop it instead of crashing.
private fun SubcategoryDto.toDomain(): Category? {
    val slug = slug ?: return null
    return Category(
        slug = slug,
        name = name?.ifEmpty { slug } ?: slug,
        coverUrl = banner?.url,
        totalViewers = viewers,
    )
}
