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
