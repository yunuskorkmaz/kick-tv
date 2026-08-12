package com.codeoxy.kicktv.feature.profile

import app.cash.turbine.test
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelsRepository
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
class ProfileViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `load emits Loading then Success when repository returns data`() = runTest {
        val repository = mockk<ChannelsRepository>()
        val detail = ChannelDetail(
            slug = "elraenn", username = "elraenn", avatarUrl = null, bannerUrl = null,
            followersCount = 412000, isLive = true, liveViewerCount = 1800,
            liveTitle = "Ranked climb", playbackUrl = "https://stream/playlist.m3u8",
        )
        coEvery { repository.getChannelDetail("elraenn") } returns detail

        val viewModel = ProfileViewModel(repository)

        viewModel.state.test {
            assertEquals(UiState.Loading, awaitItem())
            viewModel.load("elraenn")
            val success = awaitItem()
            assertTrue(success is UiState.Success)
            assertEquals(detail, (success as UiState.Success).data)
        }
    }

    @Test
    fun `load emits Error when repository returns null`() = runTest {
        val repository = mockk<ChannelsRepository>()
        coEvery { repository.getChannelDetail("missing") } returns null

        val viewModel = ProfileViewModel(repository)

        viewModel.state.test {
            assertEquals(UiState.Loading, awaitItem())
            viewModel.load("missing")
            val error = awaitItem()
            assertTrue(error is UiState.Error)
        }
    }
}
