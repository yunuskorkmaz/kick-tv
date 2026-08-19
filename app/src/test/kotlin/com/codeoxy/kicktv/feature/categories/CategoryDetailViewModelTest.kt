package com.codeoxy.kicktv.feature.categories

import androidx.paging.testing.asSnapshot
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.categories.CategoryLivestreamsPage
import com.codeoxy.kicktv.data.channels.LiveChannel
import io.mockk.coEvery
import io.mockk.coVerify
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CategoryDetailViewModelTest {

    private val repository = mockk<CategoriesRepository>()

    // Only read for the favourite marks these tests do not assert on.

    private val favoritesRepository = mockk<FavoritesRepository>(relaxed = true).also {

        every { it.favoriteSlugs } returns flowOf(emptySet())

    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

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
    fun `before load is called nothing is fetched`() = runTest {
        // The screen composes before the slug arrives from navigation; hitting
        // the API with a null category would be a wasted request at best.
        //
        // The emission itself is taken with first() rather than asSnapshot():
        // the null-slug branch hands back an already-empty PagingData, which
        // never produces the load states asSnapshot() waits on, so collecting
        // it that way would hang until the test times out.
        val viewModel = CategoryDetailViewModel(repository, favoritesRepository)

        assertNotNull(viewModel.liveChannels.first())
        coVerify(exactly = 0) { repository.getCategoryLivestreams(any(), any()) }
    }

    @Test
    fun `load emits the live channels of the requested category`() = runTest {
        coEvery { repository.getCategoryLivestreams(slug = "just-chatting", page = 1) } returns
            CategoryLivestreamsPage(channels = (1..3).map { channel(it) }, hasNextPage = false)

        val viewModel = CategoryDetailViewModel(repository, favoritesRepository)
        viewModel.load("just-chatting")

        val snapshot = viewModel.liveChannels.asSnapshot()

        assertEquals(listOf("streamer1", "streamer2", "streamer3"), snapshot.map { it.slug })
    }

    @Test
    fun `switching to another category replaces the previous results`() = runTest {
        coEvery { repository.getCategoryLivestreams(slug = "just-chatting", page = 1) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = false)
        coEvery { repository.getCategoryLivestreams(slug = "gta-v", page = 1) } returns
            CategoryLivestreamsPage(channels = listOf(channel(9)), hasNextPage = false)

        val viewModel = CategoryDetailViewModel(repository, favoritesRepository)

        viewModel.load("just-chatting")
        assertEquals(listOf("streamer1"), viewModel.liveChannels.asSnapshot().map { it.slug })

        viewModel.load("gta-v")
        assertEquals(listOf("streamer9"), viewModel.liveChannels.asSnapshot().map { it.slug })
    }

    @Test
    fun `loading the same category twice does not rebuild the pager`() = runTest {
        // Re-entering the screen for the category already showing should not
        // throw the grid away and refetch — the guard in load() exists for it.
        coEvery { repository.getCategoryLivestreams(slug = "just-chatting", page = 1) } returns
            CategoryLivestreamsPage(channels = listOf(channel(1)), hasNextPage = false)

        val viewModel = CategoryDetailViewModel(repository, favoritesRepository)
        viewModel.load("just-chatting")
        viewModel.load("just-chatting")

        val snapshot = viewModel.liveChannels.asSnapshot()

        assertEquals(listOf("streamer1"), snapshot.map { it.slug })
        // asSnapshot collects the flow once; a rebuilt pager would show up as a
        // second page-1 fetch on top of it.
        coVerify(exactly = 1) { repository.getCategoryLivestreams(slug = "just-chatting", page = 1) }
    }

    @Test
    fun `a category with nobody live yields an empty grid rather than an error`() = runTest {
        coEvery { repository.getCategoryLivestreams(slug = "quiet", page = 1) } returns
            CategoryLivestreamsPage(channels = emptyList(), hasNextPage = false)

        val viewModel = CategoryDetailViewModel(repository, favoritesRepository)
        viewModel.load("quiet")

        assertTrue(viewModel.liveChannels.asSnapshot().isEmpty())
    }
}
