package com.codeoxy.kicktv.feature.profile

import app.cash.turbine.test
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.clips.ClipsPage
import com.codeoxy.kicktv.data.clips.ClipsRepository
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.videos.Video
import com.codeoxy.kicktv.data.videos.VideosRepository
import io.mockk.Runs
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    private val channelsRepository = mockk<ChannelsRepository>()
    private val favoritesRepository = mockk<FavoritesRepository>()
    private val clipsRepository = mockk<ClipsRepository>()
    private val videosRepository = mockk<VideosRepository>()

    private fun viewModel() = ProfileViewModel(channelsRepository, favoritesRepository, clipsRepository, videosRepository)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { favoritesRepository.favoriteSlugs } returns flowOf(emptySet())
        coEvery { clipsRepository.getChannelClips("elraenn") } returns null
        coEvery { videosRepository.getLatestVideos("elraenn") } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val detail = ChannelDetail(
        slug = "elraenn", username = "elraenn", avatarUrl = null, bannerUrl = null,
        followersCount = 412000, isLive = true, liveViewerCount = 1800,
        liveTitle = "Ranked climb", playbackUrl = "https://stream/playlist.m3u8",
    )

    @Test
    fun `load emits Loading then Success when repository returns data`() = runTest {
        coEvery { channelsRepository.getChannelDetail("elraenn") } returns detail

        val viewModel = viewModel()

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
        coEvery { channelsRepository.getChannelDetail("missing") } returns null
        every { favoritesRepository.favoriteSlugs } returns flowOf(emptySet())
        coEvery { clipsRepository.getChannelClips("missing") } returns null
        coEvery { videosRepository.getLatestVideos("missing") } returns null

        val viewModel = viewModel()

        viewModel.state.test {
            assertEquals(UiState.Loading, awaitItem())
            viewModel.load("missing")
            val error = awaitItem()
            assertTrue(error is UiState.Error)
        }
    }

    @Test
    fun `load reflects whether the channel is already a favorite`() = runTest {
        coEvery { channelsRepository.getChannelDetail("elraenn") } returns detail
        every { favoritesRepository.favoriteSlugs } returns flowOf(setOf("elraenn", "sofia"))

        val viewModel = viewModel()
        viewModel.load("elraenn")

        assertEquals(true, viewModel.isFavorite.value)
    }

    @Test
    fun `toggleFavorite flips local state and persists through the repository`() = runTest {
        coEvery { channelsRepository.getChannelDetail("elraenn") } returns detail
        coEvery { favoritesRepository.toggle(any()) } just Runs

        val viewModel = viewModel()
        viewModel.load("elraenn")
        assertEquals(false, viewModel.isFavorite.value)

        viewModel.toggleFavorite(detail)

        assertEquals(true, viewModel.isFavorite.value)
        coVerify { favoritesRepository.toggle(FavoriteChannel(slug = "elraenn", username = "elraenn", avatarUrl = null)) }
    }

    @Test
    fun `load leaves clips and videos null when both endpoints fail (tabs stay hidden)`() = runTest {
        coEvery { channelsRepository.getChannelDetail("elraenn") } returns detail

        val viewModel = viewModel()
        viewModel.load("elraenn")

        assertNull(viewModel.clips.value)
        assertNull(viewModel.videos.value)
    }

    @Test
    fun `load surfaces clips and videos when the endpoints succeed`() = runTest {
        coEvery { channelsRepository.getChannelDetail("elraenn") } returns detail
        val clip = Clip(id = "c1", title = "Ace round", thumbnailUrl = null, videoUrl = "https://clip.mp4", durationSeconds = 30, viewCount = 10)
        val video = Video(uuid = "v1", title = "Yayın", thumbnailUrl = null, durationSeconds = 3600, views = 500)
        coEvery { clipsRepository.getChannelClips("elraenn") } returns ClipsPage(clips = listOf(clip), nextCursor = null)
        coEvery { videosRepository.getLatestVideos("elraenn") } returns listOf(video)

        val viewModel = viewModel()
        viewModel.load("elraenn")

        assertEquals(listOf(clip), viewModel.clips.value)
        assertEquals(listOf(video), viewModel.videos.value)
    }

    @Test
    fun `toggleFavorite does not crash when the DataStore write fails`() = runTest {
        coEvery { channelsRepository.getChannelDetail("elraenn") } returns detail
        coEvery { favoritesRepository.toggle(any()) } throws java.io.IOException("disk full")

        val viewModel = viewModel()
        viewModel.load("elraenn")

        // Must not throw out of the launched coroutine.
        viewModel.toggleFavorite(detail)

        assertEquals(false, viewModel.isFavorite.value)
    }
}
