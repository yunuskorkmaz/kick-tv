package com.codeoxy.kicktv.feature.player

import app.cash.turbine.test
import com.codeoxy.kicktv.data.chat.ChatRepository
import com.codeoxy.kicktv.data.settings.Settings
import com.codeoxy.kicktv.data.settings.SettingsRepository
import io.mockk.every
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

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerViewModelTest {

    private val settingsRepository = mockk<SettingsRepository>()
    private val chatRepository = mockk<ChatRepository>(relaxed = true)

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `reflects the chat-enabled-by-default setting`() = runTest {
        every { settingsRepository.settings } returns flowOf(Settings(chatEnabledByDefault = true))

        val viewModel = PlayerViewModel(settingsRepository, chatRepository)

        viewModel.chatEnabledByDefault.test {
            assertEquals(true, awaitItem())
        }
    }

    @Test
    fun `reflects chat disabled by default`() = runTest {
        every { settingsRepository.settings } returns flowOf(Settings(chatEnabledByDefault = false))

        val viewModel = PlayerViewModel(settingsRepository, chatRepository)

        viewModel.chatEnabledByDefault.test {
            assertEquals(false, awaitItem())
        }
    }
}
