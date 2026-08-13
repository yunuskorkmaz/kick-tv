package com.codeoxy.kicktv.feature.categories

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.channels.LiveChannel

private const val MAX_PAGES_PER_LOAD = 5

class CategoryLivestreamsPagingSource(
    private val repository: CategoriesRepository,
    private val categorySlug: String,
) : PagingSource<Int, LiveChannel>() {

    // Same feed as Home, same problem: it re-ranks between requests, so a
    // channel can land on two pages and a duplicate key crashes the grid.
    private val seenSlugs = mutableSetOf<String>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LiveChannel> {
        var page = params.key ?: 1
        return try {
            val freshChannels = mutableListOf<LiveChannel>()
            var hasNextPage: Boolean
            var pagesFetched = 0

            // Walk past all-duplicate pages: an empty page gives Paging
            // nothing to trigger the next append with, so the grid would
            // stop growing silently.
            do {
                val result = repository.getCategoryLivestreams(slug = categorySlug, page = page)
                hasNextPage = result.hasNextPage
                result.channels.filterTo(freshChannels) { seenSlugs.add(it.slug) }
                page++
                pagesFetched++
            } while (freshChannels.isEmpty() && hasNextPage && pagesFetched < MAX_PAGES_PER_LOAD)

            LoadResult.Page(
                data = freshChannels,
                // Prepend is never used (getRefreshKey returns null) and would
                // fight the dedupe, since everything above is already seen.
                prevKey = null,
                nextKey = if (hasNextPage) page else null,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, LiveChannel>): Int? = null
}
