package com.codeoxy.kicktv.feature.home

import androidx.paging.PagingSource
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.data.channels.LivestreamsPage
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveChannelsPagingSourceTest {

    private fun channel(n: Int) = LiveChannel(
        slug = "streamer$n",
        title = "Title $n",
        viewerCount = n,
        thumbnailUrl = null,
        categoryName = "Just Chatting",
        broadcasterName = "streamer$n",
        broadcasterAvatarUrl = null,
    )

    @Test
    fun `load returns Page keyed by next page number when hasNextPage is true`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 1) } returns
            LivestreamsPage(channels = (1..5).map { channel(it) }, currentPage = 1, hasNextPage = true)

        val source = LiveChannelsPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        val page = result as PagingSource.LoadResult.Page
        assertEquals(5, page.data.size)
        assertEquals("streamer1", page.data.first().slug)
        assertEquals(2, page.nextKey)
    }

    @Test
    fun `load returns Page with null nextKey when hasNextPage is false`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 3) } returns
            LivestreamsPage(channels = listOf(channel(1)), currentPage = 3, hasNextPage = false)

        val source = LiveChannelsPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Append(key = 3, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        assertEquals(null, (result as PagingSource.LoadResult.Page).nextKey)
    }

    @Test
    fun `a channel repeated on a later page is dropped so grid keys stay unique`() = runTest {
        // Kick's featured feed re-ranks between requests, so the same channel
        // really does come back on a later page — and a duplicate item key
        // crashes LazyVerticalGrid outright.
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 1) } returns
            LivestreamsPage(channels = listOf(channel(1), channel(2)), currentPage = 1, hasNextPage = true)
        coEvery { repository.getFeaturedLivestreams(page = 2) } returns
            LivestreamsPage(channels = listOf(channel(2), channel(3)), currentPage = 2, hasNextPage = false)

        val source = LiveChannelsPagingSource(repository)

        val first = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page
        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(listOf("streamer1", "streamer2"), first.data.map { it.slug })
        // streamer2 already arrived on page 1, so only streamer3 is new.
        assertEquals(listOf("streamer3"), second.data.map { it.slug })

        val allSlugs = (first.data + second.data).map { it.slug }
        assertEquals(allSlugs.size, allSlugs.toSet().size)
    }

    @Test
    fun `an all-duplicate page is walked past rather than returned empty`() = runTest {
        // Handing Paging an empty page leaves it nothing to trigger the next
        // append with, so the grid would stop growing with no spinner and no
        // error. The source keeps fetching until it has something fresh.
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 1) } returns
            LivestreamsPage(channels = listOf(channel(1)), currentPage = 1, hasNextPage = true)
        coEvery { repository.getFeaturedLivestreams(page = 2) } returns
            LivestreamsPage(channels = listOf(channel(1)), currentPage = 2, hasNextPage = true)
        coEvery { repository.getFeaturedLivestreams(page = 3) } returns
            LivestreamsPage(channels = listOf(channel(9)), currentPage = 3, hasNextPage = true)

        val source = LiveChannelsPagingSource(repository)
        source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false))

        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(listOf("streamer9"), second.data.map { it.slug })
        assertEquals(4, second.nextKey)
    }

    @Test
    fun `the walk-ahead stops at the end of the feed instead of looping`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 1) } returns
            LivestreamsPage(channels = listOf(channel(1)), currentPage = 1, hasNextPage = true)
        coEvery { repository.getFeaturedLivestreams(page = 2) } returns
            LivestreamsPage(channels = listOf(channel(1)), currentPage = 2, hasNextPage = false)

        val source = LiveChannelsPagingSource(repository)
        source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false))

        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertTrue(second.data.isEmpty())
        assertEquals(null, second.nextKey)
    }

    @Test
    fun `load returns Error result when repository throws`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(any()) } throws java.io.IOException("network down")

        val source = LiveChannelsPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Error)
    }
}
