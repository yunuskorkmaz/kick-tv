package com.codeoxy.kicktv.feature.categories

import androidx.paging.PagingSource
import com.codeoxy.kicktv.data.categories.CategoriesPage
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.categories.Category
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoriesPagingSourceTest {

    private fun category(n: Int) = Category(
        slug = "category$n",
        name = "Category $n",
        coverUrl = null,
        totalViewers = n * 100,
    )

    @Test
    fun `load returns Page keyed by next page number when hasNextPage is true`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = (1..5).map { category(it) }, hasNextPage = true)

        val source = CategoriesPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        val page = result as PagingSource.LoadResult.Page
        assertEquals(5, page.data.size)
        assertEquals("category1", page.data.first().slug)
        assertEquals(2, page.nextKey)
    }

    @Test
    fun `load returns Page with null nextKey at the end of the list`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getSubcategories(page = 3) } returns
            CategoriesPage(categories = listOf(category(1)), hasNextPage = false)

        val source = CategoriesPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Append(key = 3, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Page)
        assertEquals(null, (result as PagingSource.LoadResult.Page).nextKey)
    }

    @Test
    fun `a category repeated on a later page is dropped so grid keys stay unique`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = listOf(category(1), category(2)), hasNextPage = true)
        coEvery { repository.getSubcategories(page = 2) } returns
            CategoriesPage(categories = listOf(category(2), category(3)), hasNextPage = false)

        val source = CategoriesPagingSource(repository)

        val first = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page
        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(listOf("category1", "category2"), first.data.map { it.slug })
        // category2 already arrived on page 1, so only category3 is new.
        assertEquals(listOf("category3"), second.data.map { it.slug })

        val allSlugs = (first.data + second.data).map { it.slug }
        assertEquals(allSlugs.size, allSlugs.toSet().size)
    }

    @Test
    fun `an all-duplicate page is walked past rather than returned empty`() = runTest {
        // An empty page leaves Paging nothing to trigger the next append with,
        // so the grid would stop growing with no spinner and no error.
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = listOf(category(1)), hasNextPage = true)
        coEvery { repository.getSubcategories(page = 2) } returns
            CategoriesPage(categories = listOf(category(1)), hasNextPage = true)
        coEvery { repository.getSubcategories(page = 3) } returns
            CategoriesPage(categories = listOf(category(9)), hasNextPage = true)

        val source = CategoriesPagingSource(repository)
        source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false))

        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertEquals(listOf("category9"), second.data.map { it.slug })
        assertEquals(4, second.nextKey)
    }

    @Test
    fun `the walk-ahead stops at the end of the list instead of looping`() = runTest {
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = listOf(category(1)), hasNextPage = true)
        coEvery { repository.getSubcategories(page = 2) } returns
            CategoriesPage(categories = listOf(category(1)), hasNextPage = false)

        val source = CategoriesPagingSource(repository)
        source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false))

        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertTrue(second.data.isEmpty())
        assertEquals(null, second.nextKey)
    }

    @Test
    fun `the walk-ahead gives up after the page cap rather than hammering the API`() = runTest {
        // Every page is a duplicate and the feed claims it never ends. Without a
        // cap the source would loop until the request times out.
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = listOf(category(1)), hasNextPage = true)
        coEvery { repository.getSubcategories(page = any()) } returns
            CategoriesPage(categories = listOf(category(1)), hasNextPage = true)

        val source = CategoriesPagingSource(repository)
        source.load(PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false))

        val second = source.load(
            PagingSource.LoadParams.Append(key = 2, loadSize = 5, placeholdersEnabled = false)
        ) as PagingSource.LoadResult.Page

        assertTrue(second.data.isEmpty())
        // Five pages fetched starting at 2, so the next key is 7 — the grid can
        // still try again rather than being told the feed ended.
        assertEquals(7, second.nextKey)
    }

    @Test
    fun `load returns Error result when repository throws`() = runTest {
        // The category grid is primary content, so the repository throws and the
        // source converts it into an Error the screen can retry from.
        val repository = mockk<CategoriesRepository>()
        coEvery { repository.getSubcategories(any()) } throws java.io.IOException("network down")

        val source = CategoriesPagingSource(repository)

        val result = source.load(
            PagingSource.LoadParams.Refresh(key = null, loadSize = 5, placeholdersEnabled = false)
        )

        assertTrue(result is PagingSource.LoadResult.Error)
    }

    @Test
    fun `getRefreshKey returns null so a refresh restarts from the first page`() {
        // Prepend is never used and would fight the dedupe, since everything
        // above the current position is already in seenSlugs.
        val source = CategoriesPagingSource(mockk())

        assertEquals(null, source.getRefreshKey(androidx.paging.PagingState(
            pages = emptyList(),
            anchorPosition = 10,
            config = androidx.paging.PagingConfig(pageSize = 20),
            leadingPlaceholderCount = 0,
        )))
    }
}
