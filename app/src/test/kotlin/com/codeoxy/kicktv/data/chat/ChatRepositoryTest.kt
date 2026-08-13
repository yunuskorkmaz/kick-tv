package com.codeoxy.kicktv.data.chat

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChatroomDto
import com.codeoxy.kicktv.network.dto.ChatroomResponse
import com.codeoxy.kicktv.network.dto.EmoteDto
import com.codeoxy.kicktv.network.dto.EmoteSetDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class ChatRepositoryTest {

    private val webApi = mockk<KickWebApi>()
    private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }
    private val repo = ChatRepository(webApi, OkHttpClient(), json)

    @Test
    fun `parses a ChatMessageEvent frame with its double-encoded payload`() {
        // Pusher sends `data` as a JSON *string*, so the payload's quotes are
        // escaped inside the frame — this is the real wire format.
        val frame = "{\"event\":\"App\\\\Events\\\\ChatMessageEvent\",\"channel\":\"chatrooms.668.v2\"," +
            "\"data\":\"{\\\"id\\\":\\\"msg-1\\\",\\\"content\\\":\\\"selam\\\",\\\"type\\\":\\\"message\\\"," +
            "\\\"sender\\\":{\\\"id\\\":5,\\\"username\\\":\\\"elraenn\\\",\\\"identity\\\":{\\\"color\\\":\\\"#53FC18\\\"}}}\"}"

        val message = repo.parseChatMessage(frame)

        assertEquals("msg-1", message?.id)
        assertEquals("elraenn", message?.username)
        assertEquals("#53FC18", message?.colorHex)
        assertEquals("selam", message?.content)
    }

    @Test
    fun `ignores non-chat pusher frames`() {
        val frame = """{"event":"pusher_internal:subscription_succeeded","data":"{}","channel":"chatrooms.668.v2"}"""

        assertNull(repo.parseChatMessage(frame))
    }

    @Test
    fun `ignores malformed frames instead of throwing`() {
        assertNull(repo.parseChatMessage("not json at all"))
        assertNull(repo.parseChatMessage("""{"event":"App\\Events\\ChatMessageEvent","data":"not json"}"""))
    }

    @Test
    fun `getChatroomId returns the id`() = runTest {
        coEvery { webApi.getChatroom("elraenn") } returns ChatroomResponse(chatroom = ChatroomDto(id = 668))

        assertEquals(668, repo.getChatroomId("elraenn"))
    }

    @Test
    fun `getChatroomId returns null on failure so chat hides instead of erroring`() = runTest {
        coEvery { webApi.getChatroom("elraenn") } throws IOException("boom")

        assertNull(repo.getChatroomId("elraenn"))
    }

    @Test
    fun `getEmotes flattens channel and global sets into name-to-url pairs`() = runTest {
        coEvery { webApi.getChannelEmotes("elraenn") } returns listOf(
            EmoteSetDto(slug = "elraenn", emotes = listOf(EmoteDto(id = 111, name = "elraennLUL"))),
            EmoteSetDto(name = "Emojis", emotes = listOf(EmoteDto(id = 222, name = "emojiAngel"))),
        )

        val emotes = repo.getEmotes("elraenn")

        assertEquals("https://files.kick.com/emotes/111/fullsize", emotes["elraennLUL"])
        assertEquals("https://files.kick.com/emotes/222/fullsize", emotes["emojiAngel"])
    }

    @Test
    fun `getEmotes returns empty on failure so messages fall back to plain text`() = runTest {
        coEvery { webApi.getChannelEmotes("elraenn") } throws IOException("boom")

        assertEquals(emptyMap<String, String>(), repo.getEmotes("elraenn"))
    }
}
