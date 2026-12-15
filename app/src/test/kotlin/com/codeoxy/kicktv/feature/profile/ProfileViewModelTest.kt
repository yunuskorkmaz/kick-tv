package com.codeoxy.kicktv.feature.profile

import app.cash.turbine.test
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelPage
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.clips.ClipsPage
import com.codeoxy.kicktv.data.clips.ClipsRepository
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import com.codeoxy.kicktv.data.sync.SyncOutcome
import com.codeoxy.kicktv.data.sync.SyncScheduler
import com.codeoxy.kicktv.data.videos.Video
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
    private val positions = mockk<PlaybackPositionsRepository>(relaxed = true)
    private val syncScheduler = mockk<SyncScheduler>(relaxed = true)

    private fun viewModel() = ProfileViewModel(
        channelsRepository,
        favoritesRepository,
        clipsRepository,
        positions,
        syncScheduler,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        every { favoritesRepository.favoriteSlugs } returns flowOf(emptySet())
        every { positions.positions } returns flowOf(emptyMap())
        coEvery { syncScheduler.awaitSync() } returns SyncOutcome.OFF
        coEvery { clipsRepository.getChannelClips("elraenn") } returns null
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val detail = ChannelDetail(
        slug = "elraenn", username = "elraenn", avatarUrl = null, bannerUrl = null,
        followersCount = 412000, isLive = true, liveViewerCount = 1800,
        liveCategoryName = null,
        liveTitle = "Ranked climb", playbackUrl = "https://stream/playlist.m3u8",
    )

    private fun page(videos: List<Video> = emptyList()) = ChannelPage(detail = detail, videos = videos)

    @Test
    fun `load emits Loading then Success when repository returns data`() = runTest {
        coEvery { channelsRepository.getChannelPage("elraenn") } returns page()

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
        coEvery { channelsRepository.getChannelPage("missing") } returns null
        every { favoritesRepository.favoriteSlugs } returns flowOf(emptySet())
        coEvery { clipsRepository.getChannelClips("missing") } returns null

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
        coEvery { channelsRepository.getChannelPage("elraenn") } returns page()
        every { favoritesRepository.favoriteSlugs } returns flowOf(setOf("elraenn", "sofia"))

        val viewModel = viewModel()
        viewModel.load("elraenn")

        assertEquals(true, viewModel.isFavorite.value)
    }

    @Test
    fun `ensureLoaded does not reload a profile that is already loaded`() = runTest {
        coEvery { channelsRepository.getChannelPage("elraenn") } returns page()

        val viewModel = viewModel()
        viewModel.ensureLoaded("elraenn")
        viewModel.ensureLoaded("elraenn")

        coVerify(exactly = 1) { channelsRepository.getChannelPage("elraenn") }
        assertEquals(true, viewModel.state.value is UiState.Success)
    }

    @Test
    fun `ensureLoaded retries after a failed load`() = runTest {
        coEvery { channelsRepository.getChannelPage("elraenn") } returns null

        val viewModel = viewModel()
        viewModel.ensureLoaded("elraenn")
        viewModel.ensureLoaded("elraenn")

        coVerify(exactly = 2) { channelsRepository.getChannelPage("elraenn") }
    }

    @Test
    fun `toggleFavorite flips local state and persists through the repository`() = runTest {
        coEvery { channelsRepository.getChannelPage("elraenn") } returns page()
        coEvery { favoritesRepository.toggle(any()) } just Runs

        val viewModel = viewModel()
        viewModel.load("elraenn")
        assertEquals(false, viewModel.isFavorite.value)

        viewModel.toggleFavorite(detail)

        assertEquals(true, viewModel.isFavorite.value)
        coVerify { favoritesRepository.toggle(FavoriteChannel(slug = "elraenn", username = "elraenn", avatarUrl = null)) }
    }

    @Test
    fun `load leaves clips and videos null when the channel and clips requests fail (tabs stay hidden)`() = runTest {
        coEvery { channelsRepository.getChannelPage("elraenn") } returns null

        val viewModel = viewModel()
        viewModel.load("elraenn")

        assertNull(viewModel.clips.value)
        assertNull(viewModel.videos.value)
    }

    @Test
    fun `load surfaces clips and videos when the endpoints succeed`() = runTest {
        val clip = Clip(id = "c1", title = "Ace round", thumbnailUrl = null, videoUrl = "https://clip.mp4", durationSeconds = 30, viewCount = 10)
        val video = Video(uuid = "v1", title = "Yayın", thumbnailUrl = null, durationSeconds = 3600)
        coEvery { channelsRepository.getChannelPage("elraenn") } returns page(videos = listOf(video))
        coEvery { clipsRepository.getChannelClips("elraenn") } returns ClipsPage(clips = listOf(clip), nextCursor = null)

        val viewModel = viewModel()
        viewModel.load("elraenn")

        assertEquals(listOf(clip), viewModel.clips.value)
        assertEquals(listOf(video), viewModel.videos.value)
    }

    @Test
    fun `load asks for the channel payload once, videos ride along with it`() = runTest {
        coEvery { channelsRepository.getChannelPage("elraenn") } returns page()

        viewModel().load("elraenn")

        coVerify(exactly = 1) { channelsRepository.getChannelPage("elraenn") }
        coVerify(exactly = 0) { channelsRepository.getChannelDetail(any()) }
    }

    @Test
    fun `loadForPlayback fetches only the channel detail, no clips or past broadcasts`() = runTest {
        coEvery { channelsRepository.getChannelDetail("elraenn") } returns detail

        val viewModel = viewModel()
        viewModel.loadForPlayback("elraenn")

        assertEquals(UiState.Success(detail), viewModel.state.value)
        coVerify(exactly = 0) { channelsRepository.getChannelPage(any()) }
        coVerify(exactly = 0) { clipsRepository.getChannelClips(any()) }
    }

    @Test
    fun `toggleFavorite does not crash when the DataStore write fails`() = runTest {
        coEvery { channelsRepository.getChannelPage("elraenn") } returns page()
        coEvery { favoritesRepository.toggle(any()) } throws java.io.IOException("disk full")

        val viewModel = viewModel()
        viewModel.load("elraenn")

        // Must not throw out of the launched coroutine.
        viewModel.toggleFavorite(detail)

        assertEquals(false, viewModel.isFavorite.value)
    }

    @Test
    fun `a part-watched recording reports how far through it the viewer got`() = runTest {
        val halfWatched = Video(uuid = "v1", title = "Yayın", thumbnailUrl = null, durationSeconds = 3600)
        val untouched = Video(uuid = "v2", title = "Yayın", thumbnailUrl = null, durationSeconds = 3600)
        coEvery { channelsRepository.getChannelPage("elraenn") } returns
            ChannelPage(detail = detail, videos = listOf(halfWatched, untouched))
        every { positions.positions } returns flowOf(mapOf("v1" to 1_800_000L))

        val viewModel = viewModel()
        viewModel.load("elraenn")

        // Half an hour into an hour: the line under the thumbnail is drawn
        // from this. A recording never started reports nothing at all, so no
        // line is drawn on it.
        assertEquals(0.5f, viewModel.watchedFractions.value["v1"])
        assertNull(viewModel.watchedFractions.value["v2"])
    }

    @Test
    fun `a recording with no duration reports nothing rather than dividing by zero`() = runTest {
        val live = Video(uuid = "v1", title = "Şu an yayında", thumbnailUrl = null, durationSeconds = 0)
        coEvery { channelsRepository.getChannelPage("elraenn") } returns
            ChannelPage(detail = detail, videos = listOf(live))
        every { positions.positions } returns flowOf(mapOf("v1" to 60_000L))

        val viewModel = viewModel()
        viewModel.load("elraenn")

        assertNull(viewModel.watchedFractions.value["v1"])
    }
}
