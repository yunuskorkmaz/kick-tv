package com.codeoxy.kicktv.feature.favorites

import app.cash.turbine.test
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveStatus
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.settings.FavoritesSortOrder
import com.codeoxy.kicktv.data.settings.Settings
import com.codeoxy.kicktv.data.settings.SettingsRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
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
class FavoritesViewModelTest {

    private val favoritesRepository = mockk<FavoritesRepository>()
    private val settingsRepository = mockk<SettingsRepository>()
    private val channelsRepository = mockk<ChannelsRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun live(isLive: Boolean, viewerCount: Int = 0) = LiveStatus(
        isLive = isLive,
        viewerCount = viewerCount,
        title = if (isLive) "Live now" else null,
    )

    @Test
    fun `empty favorites emits Success with an empty list, no network calls`() = runTest {
        every { favoritesRepository.favorites } returns flowOf(emptyList())
        every { settingsRepository.settings } returns flowOf(Settings())

        val viewModel = FavoritesViewModel(favoritesRepository, settingsRepository, channelsRepository)

        viewModel.state.test {
            val success = awaitItem()
            assertTrue(success is UiState.Success)
            assertEquals(emptyList<FavoriteChannelStatus>(), (success as UiState.Success).data)
        }
    }

    @Test
    fun `live-first sort groups live channels above offline, alphabetical within each group`() = runTest {
        every { favoritesRepository.favorites } returns flowOf(
            listOf(
                FavoriteChannel(slug = "zeta", username = "zeta"),
                FavoriteChannel(slug = "alraenn", username = "alraenn"),
                FavoriteChannel(slug = "beta", username = "beta"),
            ),
        )
        every { settingsRepository.settings } returns flowOf(Settings(favoritesSortOrder = FavoritesSortOrder.LIVE_FIRST))
        coEvery { channelsRepository.getLiveStatus("zeta") } returns live(isLive = false)
        coEvery { channelsRepository.getLiveStatus("alraenn") } returns live(isLive = true, viewerCount = 500)
        coEvery { channelsRepository.getLiveStatus("beta") } returns live(isLive = true, viewerCount = 200)

        val viewModel = FavoritesViewModel(favoritesRepository, settingsRepository, channelsRepository)

        viewModel.state.test {
            val success = awaitItem() as UiState.Success
            assertEquals(listOf("alraenn", "beta", "zeta"), success.data.map { it.slug })
            assertEquals(listOf(true, true, false), success.data.map { it.isLive })
        }
    }

    @Test
    fun `alphabetical sort ignores live status`() = runTest {
        every { favoritesRepository.favorites } returns flowOf(
            listOf(
                FavoriteChannel(slug = "zeta", username = "zeta"),
                FavoriteChannel(slug = "alraenn", username = "alraenn"),
            ),
        )
        every { settingsRepository.settings } returns flowOf(Settings(favoritesSortOrder = FavoritesSortOrder.ALPHABETICAL))
        coEvery { channelsRepository.getLiveStatus("zeta") } returns live(isLive = true)
        coEvery { channelsRepository.getLiveStatus("alraenn") } returns live(isLive = false)

        val viewModel = FavoritesViewModel(favoritesRepository, settingsRepository, channelsRepository)

        viewModel.state.test {
            val success = awaitItem() as UiState.Success
            assertEquals(listOf("alraenn", "zeta"), success.data.map { it.slug })
        }
    }

    @Test
    fun `falls back to the cached snapshot as not-live when one channel's refresh fails`() = runTest {
        every { favoritesRepository.favorites } returns flowOf(
            listOf(
                FavoriteChannel(slug = "elraenn", username = "elraenn-cached", avatarUrl = "https://img/cached.jpg"),
                FavoriteChannel(slug = "sofia", username = "sofia"),
            ),
        )
        every { settingsRepository.settings } returns flowOf(Settings())
        coEvery { channelsRepository.getLiveStatus("elraenn") } returns null
        coEvery { channelsRepository.getLiveStatus("sofia") } returns live(isLive = false)

        val viewModel = FavoritesViewModel(favoritesRepository, settingsRepository, channelsRepository)

        viewModel.state.test {
            val success = awaitItem() as UiState.Success
            val status = success.data.single { it.slug == "elraenn" }
            assertEquals("elraenn-cached", status.username)
            assertEquals("https://img/cached.jpg", status.avatarUrl)
            assertEquals(false, status.isLive)
        }
    }

    @Test
    fun `emits Error with retry when every channel fails to refresh`() = runTest {
        every { favoritesRepository.favorites } returns flowOf(
            listOf(FavoriteChannel(slug = "elraenn", username = "elraenn")),
        )
        every { settingsRepository.settings } returns flowOf(Settings())
        coEvery { channelsRepository.getLiveStatus("elraenn") } returns null

        val viewModel = FavoritesViewModel(favoritesRepository, settingsRepository, channelsRepository)

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Error)
        }
    }

    @Test
    fun `a background refresh does not re-emit Loading once a list is already showing`() = runTest {
        every { favoritesRepository.favorites } returns flowOf(
            listOf(FavoriteChannel(slug = "elraenn", username = "elraenn")),
        )
        every { settingsRepository.settings } returns flowOf(Settings())
        // Viewer count differs between calls so the re-fetch produces a
        // genuinely new Success value instead of an equal (deduped) one.
        coEvery { channelsRepository.getLiveStatus("elraenn") } returnsMany listOf(
            live(isLive = true, viewerCount = 100),
            live(isLive = true, viewerCount = 200),
        )

        val viewModel = FavoritesViewModel(favoritesRepository, settingsRepository, channelsRepository)

        viewModel.state.test {
            assertTrue(awaitItem() is UiState.Success)
            viewModel.retry()
            // The re-fetch resolves synchronously under UnconfinedTestDispatcher —
            // the only re-emission should be another Success, never a Loading blip.
            val second = awaitItem()
            assertTrue(second is UiState.Success)
            assertEquals(200, (second as UiState.Success).data.single().liveViewerCount)
        }
    }

    @Test
    fun `changing the sort order re-sorts in place without re-fetching live status`() = runTest {
        every { favoritesRepository.favorites } returns flowOf(
            listOf(
                FavoriteChannel(slug = "zeta", username = "zeta"),
                FavoriteChannel(slug = "alraenn", username = "alraenn"),
            ),
        )
        val settings = MutableStateFlow(Settings(favoritesSortOrder = FavoritesSortOrder.LIVE_FIRST))
        every { settingsRepository.settings } returns settings
        coEvery { channelsRepository.getLiveStatus("zeta") } returns live(isLive = true)
        coEvery { channelsRepository.getLiveStatus("alraenn") } returns live(isLive = false)

        val viewModel = FavoritesViewModel(favoritesRepository, settingsRepository, channelsRepository)

        viewModel.state.test {
            assertEquals(listOf("zeta", "alraenn"), (awaitItem() as UiState.Success).data.map { it.slug })

            settings.value = Settings(favoritesSortOrder = FavoritesSortOrder.ALPHABETICAL)

            assertEquals(listOf("alraenn", "zeta"), (awaitItem() as UiState.Success).data.map { it.slug })
        }
        // One fetch per channel for the initial list; the sort change added none.
        coVerify(exactly = 1) { channelsRepository.getLiveStatus("zeta") }
        coVerify(exactly = 1) { channelsRepository.getLiveStatus("alraenn") }
    }
}
