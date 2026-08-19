package com.codeoxy.kicktv.feature.clip

import app.cash.turbine.test
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.clips.ClipsRepository
import io.mockk.coEvery
import androidx.media3.datasource.HttpDataSource
import com.codeoxy.kicktv.data.settings.Settings
import com.codeoxy.kicktv.data.settings.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClipPlayerViewModelTest {

    private val repository = mockk<ClipsRepository>()

    // Only handed to the player, which these tests never build.

    private val httpDataSourceFactory = mockk<HttpDataSource.Factory>(relaxed = true)

    // Only read for the quality ceiling; these tests never build a player.

    private val settingsRepository = mockk<SettingsRepository>().also {

        every { it.settings } returns flowOf(Settings())

    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun clip(id: String, videoUrl: String?) = Clip(
        id = id,
        title = "Enfes an",
        thumbnailUrl = "https://img/$id.jpg",
        videoUrl = videoUrl,
        durationSeconds = 30,
        viewCount = 1_200,
    )

    @Test
    fun `a playable clip emits Success carrying the video url`() = runTest {
        coEvery { repository.getClip("clip-1") } returns
            clip("clip-1", "https://clips.kick.com/clip-1.mp4")

        val viewModel = ClipPlayerViewModel(repository, httpDataSourceFactory, settingsRepository)
        viewModel.load("clip-1")

        viewModel.state.test {
            val state = awaitItem()
            assertTrue(state is UiState.Success)
            assertEquals("https://clips.kick.com/clip-1.mp4", (state as UiState.Success).data.videoUrl)
        }
    }

    @Test
    fun `a clip that arrives without a video url is an Error, not a blank player`() = runTest {
        // The clip endpoint can return metadata with no playable asset. Handing
        // that to the player would leave a black screen with no way back, so it
        // has to surface as an Error instead.
        coEvery { repository.getClip("clip-2") } returns clip("clip-2", videoUrl = null)

        val viewModel = ClipPlayerViewModel(repository, httpDataSourceFactory, settingsRepository)
        viewModel.load("clip-2")

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Error)
        }
    }

    @Test
    fun `a repository that fails soft to null becomes Error rather than a crash`() = runTest {
        // getClip swallows its own failure and returns null — the ViewModel is
        // the layer that turns that into a retryable Error.
        coEvery { repository.getClip("gone") } returns null

        val viewModel = ClipPlayerViewModel(repository, httpDataSourceFactory, settingsRepository)
        viewModel.load("gone")

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Error)
        }
    }

    @Test
    fun `state starts at Loading before load is called`() = runTest {
        val viewModel = ClipPlayerViewModel(repository, httpDataSourceFactory, settingsRepository)

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Loading)
        }
    }

    @Test
    fun `a second load switches to the new clip instead of keeping the old one`() = runTest {
        coEvery { repository.getClip("first") } returns clip("first", "https://clips.kick.com/first.mp4")
        coEvery { repository.getClip("second") } returns clip("second", "https://clips.kick.com/second.mp4")

        val viewModel = ClipPlayerViewModel(repository, httpDataSourceFactory, settingsRepository)
        viewModel.load("first")

        viewModel.state.test {
            assertEquals("first", (awaitItem() as UiState.Success).data.id)

            viewModel.load("second")

            // The intermediate Loading is not asserted: state is a StateFlow and
            // under UnconfinedTestDispatcher the whole load body runs to
            // completion synchronously, so the Loading write is conflated away
            // before any collector can observe it.
            assertEquals("second", (awaitItem() as UiState.Success).data.id)
        }
    }

    @Test
    fun `a failed reload replaces the previous clip with Error`() = runTest {
        coEvery { repository.getClip("first") } returns clip("first", "https://clips.kick.com/first.mp4")
        coEvery { repository.getClip("broken") } returns null

        val viewModel = ClipPlayerViewModel(repository, httpDataSourceFactory, settingsRepository)
        viewModel.load("first")

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Success)

            viewModel.load("broken")

            assertTrue(awaitItem() is UiState.Error)
        }
    }
}
