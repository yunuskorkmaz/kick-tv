package com.codeoxy.kicktv.feature.home

import androidx.paging.testing.asSnapshot
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.data.channels.LivestreamsPage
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
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `liveChannels flow emits repository data`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getFeaturedLivestreams(page = 1) } returns
            LivestreamsPage(
                channels = listOf(
                    LiveChannel("a", "Title A", 100, null, "IRL", "a", null),
                    LiveChannel("b", "Title B", 200, null, "Valorant", "b", null),
                ),
                currentPage = 1,
                hasNextPage = false,
            )

        val viewModel = HomeViewModel(repository)

        val snapshot = viewModel.liveChannels.asSnapshot()

        assertEquals(2, snapshot.size)
        assertEquals("a", snapshot.first().slug)
    }
}
