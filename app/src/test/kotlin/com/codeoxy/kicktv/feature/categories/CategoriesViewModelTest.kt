package com.codeoxy.kicktv.feature.categories

import androidx.paging.testing.asSnapshot
import com.codeoxy.kicktv.data.categories.CategoriesPage
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.categories.Category
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CategoriesViewModelTest {

    private val repository = mockk<CategoriesRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun category(n: Int) = Category(
        slug = "category$n",
        name = "Category $n",
        coverUrl = null,
        totalViewers = n * 100,
    )

    @Test
    fun `the paging flow emits the categories the repository returns`() = runTest {
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = (1..3).map { category(it) }, hasNextPage = false)

        val viewModel = CategoriesViewModel(repository)

        val snapshot = viewModel.categories.asSnapshot()

        assertEquals(listOf("category1", "category2", "category3"), snapshot.map { it.slug })
        assertEquals("Category 1", snapshot.first().name)
    }

    @Test
    fun `scrolling past the first page appends the next one`() = runTest {
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = (1..3).map { category(it) }, hasNextPage = true)
        coEvery { repository.getSubcategories(page = 2) } returns
            CategoriesPage(categories = (4..6).map { category(it) }, hasNextPage = false)

        val viewModel = CategoriesViewModel(repository)

        val snapshot = viewModel.categories.asSnapshot {
            scrollTo(index = 3)
        }

        assertEquals(
            listOf("category1", "category2", "category3", "category4", "category5", "category6"),
            snapshot.map { it.slug },
        )
    }

    @Test
    fun `an empty first page yields an empty grid rather than an error`() = runTest {
        coEvery { repository.getSubcategories(page = 1) } returns
            CategoriesPage(categories = emptyList(), hasNextPage = false)

        val viewModel = CategoriesViewModel(repository)

        assertTrue(viewModel.categories.asSnapshot().isEmpty())
    }
}
