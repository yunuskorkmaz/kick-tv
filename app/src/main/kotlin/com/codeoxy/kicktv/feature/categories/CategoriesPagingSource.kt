package com.codeoxy.kicktv.feature.categories

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.codeoxy.kicktv.data.categories.Category
import com.codeoxy.kicktv.data.categories.CategoriesRepository

private const val MAX_PAGES_PER_LOAD = 5

class CategoriesPagingSource(
    private val repository: CategoriesRepository,
) : PagingSource<Int, Category>() {

    // Guards against a duplicate slug arriving on two pages, which would
    // crash the grid on a repeated item key — the same failure the live
    // feeds hit in practice.
    private val seenSlugs = mutableSetOf<String>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Category> {
        var page = params.key ?: 1
        return try {
            val freshCategories = mutableListOf<Category>()
            var hasNextPage: Boolean
            var pagesFetched = 0

            do {
                val result = repository.getSubcategories(page = page)
                hasNextPage = result.hasNextPage
                result.categories.filterTo(freshCategories) { seenSlugs.add(it.slug) }
                page++
                pagesFetched++
            } while (freshCategories.isEmpty() && hasNextPage && pagesFetched < MAX_PAGES_PER_LOAD)

            LoadResult.Page(
                data = freshCategories,
                // Prepend is never used (getRefreshKey returns null) and would
                // fight the dedupe, since everything above is already seen.
                prevKey = null,
                nextKey = if (hasNextPage) page else null,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, Category>): Int? = null
}
