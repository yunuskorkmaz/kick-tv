package com.codeoxy.kicktv.feature.home

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel

class LiveChannelsPagingSource(
    private val repository: ChannelsRepository,
) : PagingSource<Int, LiveChannel>() {

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LiveChannel> {
        val page = params.key ?: 1
        return try {
            val result = repository.getFeaturedLivestreams(page = page)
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
