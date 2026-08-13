package com.codeoxy.kicktv.feature.home

import androidx.paging.PagingSource
import androidx.paging.PagingState
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel

// Guards the walk-ahead below: a feed that returns nothing but repeats for
// a long stretch shouldn't turn one scroll into an unbounded request loop.
private const val MAX_PAGES_PER_LOAD = 5

class LiveChannelsPagingSource(
    private val repository: ChannelsRepository,
) : PagingSource<Int, LiveChannel>() {

    // Kick's featured feed is ordered by live activity and re-ranks between
    // requests, so the same channel can appear on more than one page (44 of
    // 560 entries were repeats when walking the whole feed). LazyVerticalGrid
    // crashes outright on a duplicate item key, so repeats are dropped here
    // rather than reaching the UI.
    //
    // Not synchronized: Paging serializes load() per source instance, and a
    // refresh builds a new instance (getRefreshKey returns null, so paging
    // always restarts at page 1 with an empty set).
    private val seenSlugs = mutableSetOf<String>()

    override suspend fun load(params: LoadParams<Int>): LoadResult<Int, LiveChannel> {
        var page = params.key ?: 1
        return try {
            val freshChannels = mutableListOf<LiveChannel>()
            var hasNextPage: Boolean
            var pagesFetched = 0

            // Keep walking while every channel on a page is one we've already
            // shown: handing Paging an empty page leaves it with nothing new
            // to trigger the next append, and the grid would stop growing
            // with no spinner and no error.
            do {
                val result = repository.getFeaturedLivestreams(page = page)
                hasNextPage = result.hasNextPage
                result.channels.filterTo(freshChannels) { seenSlugs.add(it.slug) }
                page++
                pagesFetched++
            } while (freshChannels.isEmpty() && hasNextPage && pagesFetched < MAX_PAGES_PER_LOAD)

            LoadResult.Page(
                data = freshChannels,
                // Prepend is never used: getRefreshKey returns null, so paging
                // only ever walks forward from page 1. A real prevKey would
                // also fight the dedupe, since everything above is already seen.
                prevKey = null,
                nextKey = if (hasNextPage) page else null,
            )
        } catch (e: Exception) {
            LoadResult.Error(e)
        }
    }

    override fun getRefreshKey(state: PagingState<Int, LiveChannel>): Int? = null
}
