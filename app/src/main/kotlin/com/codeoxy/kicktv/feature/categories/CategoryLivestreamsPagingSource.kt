package com.codeoxy.kicktv.feature.categories

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.channels.LiveChannel

class CategoryLivestreamsPagingSource(
    private val repository: CategoriesRepository,
    private val categorySlug: String,
) : PagingSource<Int, LiveChannel>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LiveChannel> {
        val page = params.key ?: 1
        return try {
            val result = repository.getCategoryLivestreams(slug = categorySlug, page = page)
            LoadResult.Page(
                data = result.channels,
                prevKey = if (page > 1) page - 1 else null,
                nextKey = if (result.hasNextPage) page + 1 else null,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, LiveChannel>): Int? = null
}
