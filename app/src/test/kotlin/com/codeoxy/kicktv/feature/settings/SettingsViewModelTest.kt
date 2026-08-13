package com.codeoxy.kicktv.feature.settings

import com.codeoxy.kicktv.data.settings.FavoritesSortOrder
import com.codeoxy.kicktv.data.settings.Settings
import com.codeoxy.kicktv.data.settings.SettingsRepository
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
import org.junit.Before
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    private val repository = mockk<SettingsRepository>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `exposes the stored settings`() = runTest {
        every { repository.settings } returns flowOf(
            Settings(chatEnabledByDefault = false, favoritesSortOrder = FavoritesSortOrder.ALPHABETICAL),
        )

        val viewModel = SettingsViewModel(repository)

        assertEquals(false, viewModel.settings.value.chatEnabledByDefault)
        assertEquals(FavoritesSortOrder.ALPHABETICAL, viewModel.settings.value.favoritesSortOrder)
    }

    @Test
    fun `toggleChatEnabledByDefault persists through the repository`() = runTest {
        every { repository.settings } returns flowOf(Settings())
        coEvery { repository.toggleChatEnabledByDefault() } just Runs

        SettingsViewModel(repository).toggleChatEnabledByDefault()

        coVerify { repository.toggleChatEnabledByDefault() }
    }

    @Test
    fun `setFavoritesSortOrder persists through the repository`() = runTest {
        every { repository.settings } returns flowOf(Settings())
        coEvery { repository.setFavoritesSortOrder(any()) } just Runs

        SettingsViewModel(repository).setFavoritesSortOrder(FavoritesSortOrder.ALPHABETICAL)

        coVerify { repository.setFavoritesSortOrder(FavoritesSortOrder.ALPHABETICAL) }
    }

    @Test
    fun `a failed write does not crash the screen`() = runTest {
        every { repository.settings } returns flowOf(Settings())
        coEvery { repository.toggleChatEnabledByDefault() } throws IOException("disk full")

        // Must not throw out of the launched coroutine.
        SettingsViewModel(repository).toggleChatEnabledByDefault()
    }
}
