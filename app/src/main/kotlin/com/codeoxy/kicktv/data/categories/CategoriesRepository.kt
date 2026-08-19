package com.codeoxy.kicktv.data.categories

import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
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
    // Goes through the repository rather than the API so a category opened
    // straight after browsing home reads the pages home just fetched.
    private val channelsRepository: ChannelsRepository,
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
     *
     * Filters Home's featured feed by category rather than asking a
     * category-specific endpoint, because neither of those works (verified
     * 2026-08-14):
     *  - /stream/featured-livestreams?subcategory= silently ignores the filter
     *    and returns the same unfiltered list for every category.
     *  - /stream/livestreams?subcategory= does filter, but serves a different
     *    pool of channels whose viewer counts are all zero — cross-checked
     *    against /api/v2/channels/{slug}/livestream and /current-viewers,
     *    which agree, so the channels really are empty. Meanwhile the featured
     *    feed carries the same category's busy channels with real counts.
     *
     * The trade-off is that a page here holds only the entries of one category
     * out of a fixed-size featured page, so pages come back small. The paging
     * source walks ahead until it has something to show.
     */
    suspend fun getCategoryLivestreams(slug: String, page: Int): CategoryLivestreamsPage {
        val featured = channelsRepository.getFeaturedLivestreams(page = page)
        return CategoryLivestreamsPage(
            channels = featured.channels.filter { slug in it.categorySlugs },
            hasNextPage = featured.hasNextPage,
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
