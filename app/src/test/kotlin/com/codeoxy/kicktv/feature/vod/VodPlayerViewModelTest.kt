package com.codeoxy.kicktv.feature.vod

import app.cash.turbine.test
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.videos.VideoSource
import com.codeoxy.kicktv.data.playback.PlaybackPositionsRepository
import com.codeoxy.kicktv.data.sync.SyncOutcome
import com.codeoxy.kicktv.data.sync.SyncScheduler
import com.codeoxy.kicktv.data.videos.VideosRepository
import io.mockk.coEvery
import androidx.media3.datasource.HttpDataSource
import com.codeoxy.kicktv.data.settings.Settings
import com.codeoxy.kicktv.data.settings.SettingsRepository
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CoroutineScope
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
class VodPlayerViewModelTest {

    private val repository = mockk<VideosRepository>()

    // Only handed to the player, which these tests never build.

    private val httpDataSourceFactory = mockk<HttpDataSource.Factory>(relaxed = true)

    // Only read for the quality ceiling; these tests never build a player.

    private val settingsRepository = mockk<SettingsRepository>().also {

        every { it.settings } returns flowOf(Settings())

    }
    private val positions = mockk<PlaybackPositionsRepository>(relaxed = true)
    private val syncScheduler = mockk<SyncScheduler>(relaxed = true)
    private val appScope = CoroutineScope(UnconfinedTestDispatcher())

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        coEvery { syncScheduler.awaitSync() } returns SyncOutcome.OFF
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun source(uuid: String) = VideoSource(
        uuid = uuid,
        title = "Dünkü yayın",
        hlsUrl = "https://stream.kick.com/$uuid/master.m3u8",
    )

    @Test
    fun `a resolved VOD emits Success carrying the playable source`() = runTest {
        coEvery { repository.getVideoSource("abc-123") } returns source("abc-123")

        val viewModel = VodPlayerViewModel(repository, positions, httpDataSourceFactory, settingsRepository, syncScheduler, appScope)
        viewModel.load("abc-123")

        viewModel.state.test {
            val state = awaitItem()
            assertTrue(state is UiState.Success)
            assertEquals(
                "https://stream.kick.com/abc-123/master.m3u8",
                (state as UiState.Success).data.hlsUrl,
            )
        }
    }

    @Test
    fun `a repository that fails soft to null becomes Error rather than a crash`() = runTest {
        // getVideoSource swallows its own failure and returns null — the
        // ViewModel is the layer that has to turn that into a retryable
        // Error, otherwise the screen sits on Loading forever.
        coEvery { repository.getVideoSource("gone") } returns null

        val viewModel = VodPlayerViewModel(repository, positions, httpDataSourceFactory, settingsRepository, syncScheduler, appScope)
        viewModel.load("gone")

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Error)
        }
    }

    @Test
    fun `state starts at Loading before load is called`() = runTest {
        val viewModel = VodPlayerViewModel(repository, positions, httpDataSourceFactory, settingsRepository, syncScheduler, appScope)

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Loading)
        }
    }

    @Test
    fun `a second load switches to the new VOD instead of keeping the old one`() = runTest {
        coEvery { repository.getVideoSource("first") } returns source("first")
        coEvery { repository.getVideoSource("second") } returns source("second")

        val viewModel = VodPlayerViewModel(repository, positions, httpDataSourceFactory, settingsRepository, syncScheduler, appScope)
        viewModel.load("first")

        viewModel.state.test {
            assertEquals("first", (awaitItem() as UiState.Success).data.uuid)

            viewModel.load("second")

            // The intermediate Loading is not asserted: state is a StateFlow and
            // under UnconfinedTestDispatcher the whole load body runs to
            // completion synchronously, so the Loading write is conflated away
            // before any collector can observe it.
            assertEquals("second", (awaitItem() as UiState.Success).data.uuid)
        }
    }

    @Test
    fun `a failed reload replaces the previous VOD with Error, never leaves it playing`() = runTest {
        coEvery { repository.getVideoSource("first") } returns source("first")
        coEvery { repository.getVideoSource("broken") } returns null

        val viewModel = VodPlayerViewModel(repository, positions, httpDataSourceFactory, settingsRepository, syncScheduler, appScope)
        viewModel.load("first")

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Success)

            viewModel.load("broken")

            assertTrue(awaitItem() is UiState.Error)
        }
    }
}
