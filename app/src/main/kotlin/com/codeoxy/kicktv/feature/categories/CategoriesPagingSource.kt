package com.codeoxy.kicktv.feature.categories

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.codeoxy.kicktv.data.categories.Category
import com.codeoxy.kicktv.data.categories.CategoriesRepository

class CategoriesPagingSource(
    private val repository: CategoriesRepository,
) : PagingSource<Int, Category>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, Category> {
        val page = params.key ?: 1
        return try {
            val result = repository.getSubcategories(page = page)
            LoadResult.Page(
                data = result.categories,
                prevKey = if (page > 1) page - 1 else null,
                nextKey = if (result.hasNextPage) page + 1 else null,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, Category>): Int? = null
}
