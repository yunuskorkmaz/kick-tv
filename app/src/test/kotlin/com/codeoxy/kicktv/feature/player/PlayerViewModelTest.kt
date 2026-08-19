package com.codeoxy.kicktv.feature.player

import app.cash.turbine.test
import com.codeoxy.kicktv.data.chat.ChatMessage
import com.codeoxy.kicktv.data.chat.ChatRepository
import com.codeoxy.kicktv.data.settings.Settings
import com.codeoxy.kicktv.data.settings.SettingsRepository
import io.mockk.coEvery
import io.mockk.every
import androidx.media3.datasource.HttpDataSource
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
class PlayerViewModelTest {

    private val settingsRepository = mockk<SettingsRepository>()

    // Only handed to the player, which these tests never build.

    private val httpDataSourceFactory = mockk<HttpDataSource.Factory>(relaxed = true)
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

        val viewModel = PlayerViewModel(settingsRepository, chatRepository, httpDataSourceFactory)

        viewModel.chatEnabledByDefault.test {
            assertEquals(true, awaitItem())
        }
    }

    @Test
    fun `reflects chat disabled by default`() = runTest {
        every { settingsRepository.settings } returns flowOf(Settings(chatEnabledByDefault = false))

        val viewModel = PlayerViewModel(settingsRepository, chatRepository, httpDataSourceFactory)

        viewModel.chatEnabledByDefault.test {
            assertEquals(false, awaitItem())
        }
    }

    @Test
    fun `batches incoming messages instead of publishing one at a time`() = runTest {
        val viewModel = connectedViewModel(messages = (1..3).map(::chatMessage))

        // The socket has already delivered all three, but nothing reaches the
        // panel until the publish tick — that batching is the whole point.
        assertTrue(viewModel.messages.value.isEmpty())

        advanceTimeBy(300)

        assertEquals(listOf("1", "2", "3"), viewModel.messages.value.map { it.id })
        viewModel.disconnectChat()
    }

    @Test
    fun `keeps only the newest messages once the window is full`() = runTest {
        val viewModel = connectedViewModel(messages = (1..200).map(::chatMessage))

        advanceTimeBy(300)

        val ids = viewModel.messages.value.map { it.id }
        assertEquals(60, ids.size)
        assertEquals("141", ids.first())
        assertEquals("200", ids.last())
        viewModel.disconnectChat()
    }

    @Test
    fun `publishes nothing when the channel has no chatroom`() = runTest {
        every { settingsRepository.settings } returns flowOf(Settings())
        coEvery { chatRepository.getEmotes(any()) } returns emptyMap()
        coEvery { chatRepository.getChatroomId(SLUG) } returns null

        val viewModel = PlayerViewModel(settingsRepository, chatRepository, httpDataSourceFactory)
        viewModel.connectChat(SLUG)
        advanceTimeBy(300)

        assertTrue(viewModel.messages.value.isEmpty())
        // And says so, rather than leaving the panel on "connecting..."
        assertEquals(false, viewModel.chatAvailable.value)
        viewModel.disconnectChat()
        assertNull(viewModel.chatAvailable.value)
    }

    private fun connectedViewModel(messages: List<ChatMessage>): PlayerViewModel {
        every { settingsRepository.settings } returns flowOf(Settings())
        coEvery { chatRepository.getEmotes(any()) } returns emptyMap()
        coEvery { chatRepository.getChatroomId(SLUG) } returns CHATROOM_ID
        every { chatRepository.messages(CHATROOM_ID) } returns flowOf(*messages.toTypedArray())

        return PlayerViewModel(settingsRepository, chatRepository, httpDataSourceFactory).also { it.connectChat(SLUG) }
    }

    private companion object {
        const val SLUG = "elraenn"
        const val CHATROOM_ID = 7

        fun chatMessage(index: Int) = ChatMessage(
            id = index.toString(),
            username = "izleyici$index",
            colorHex = null,
            content = "merhaba",
        )
    }
}
