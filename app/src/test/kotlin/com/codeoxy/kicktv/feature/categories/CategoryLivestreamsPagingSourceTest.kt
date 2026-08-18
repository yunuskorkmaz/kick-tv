package com.codeoxy.kicktv.feature.categories

import androidx.paging.PagingSource
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.categories.CategoryLivestreamsPage
import com.codeoxy.kicktv.data.channels.LiveChannel
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryLivestreamsPagingSourceTest {

    private val slug = "just-chatting"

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
    fun `load asks for the category it was constructed with`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 1) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = false)

        val source = CategoryLivestreamsPagingSource(repository, slug)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        assertEquals(listOf("streamer1"), (result as PagingSource.LoadResult.Page).data.map { it.slug })
    }

    @Test
    fun `load returns Page keyed by next page number when hasNextPage is true`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 1) } returns
            CategoryLivestreamsPage(channels = (1..5).map { channel(it) }, hasNextPage = true)

        val source = CategoryLivestreamsPagingSource(repository, slug)

        val page = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(5, page.data.size)
        assertEquals(2, page.nextKey)
    }

    @Test
    fun `load returns Page with null nextKey at the end of the category`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 3) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = false)

        val source = CategoryLivestreamsPagingSource(repository, slug)

        val result = source.load(
            PagingSource.LoadParams.Append(key = 3, loadSize = 5, placeholdersEnabled = false)
        )

        assertEquals(null, (result as PagingSource.LoadResult.Page).nextKey)
    }

    @Test
    fun `a channel repeated on a later page is dropped so grid keys stay unique`() = runTest {
        // Same feed as Home, same problem: it re-ranks between requests, so a
        // channel really does come back on a later page and a duplicate item
        // key crashes the grid outright.
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 1) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1), channel(2)), hasNextPage = true)
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 2) } returns
            CategoryLivestreamsPage(channels = listOf(channel(2), channel(3)), hasNextPage = false)

        val source = CategoryLivestreamsPagingSource(repository, slug)

        val first = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page
        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(listOf("streamer1", "streamer2"), first.data.map { it.slug })
        assertEquals(listOf("streamer3"), second.data.map { it.slug })

        val allSlugs = (first.data + second.data).map { it.slug }
        assertEquals(allSlugs.size, allSlugs.toSet().size)
    }

    @Test
    fun `an all-duplicate page is walked past rather than returned empty`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 1) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = true)
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 2) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = true)
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 3) } returns
            CategoryLivestreamsPage(channels = listOf(channel(9)), hasNextPage = true)

        val source = CategoryLivestreamsPagingSource(repository, slug)
        source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false))

        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(listOf("streamer9"), second.data.map { it.slug })
        assertEquals(4, second.nextKey)
    }

    @Test
    fun `the walk-ahead stops at the end of the category instead of looping`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 1) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = true)
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 2) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = false)

        val source = CategoryLivestreamsPagingSource(repository, slug)
        source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false))

        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertTrue(second.data.isEmpty())
        assertEquals(null, second.nextKey)
    }

    @Test
    fun `an empty category returns an empty page rather than an error`() = runTest {
        // A category with nobody live is a normal state, not a failure — the
        // screen shows an empty grid, not a retry button.
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = slug, page = 1) } returns
            CategoryLivestreamsPage(channels = emptyList(), hasNextPage = false)

        val source = CategoryLivestreamsPagingSource(repository, slug)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        assertTrue((result as PagingSource.LoadResult.Page).data.isEmpty())
        assertEquals(null, result.nextKey)
    }

    @Test
    fun `load returns Error result when repository throws`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getCategoryLivestreams(slug = any(), page = any()) } throws
            java.io.IOException("network down")

        val source = CategoryLivestreamsPagingSource(repository, slug)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Error)
    }
}
