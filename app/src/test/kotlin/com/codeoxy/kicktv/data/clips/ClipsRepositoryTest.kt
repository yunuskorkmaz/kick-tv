package com.codeoxy.kicktv.data.clips

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChannelClipsResponse
import com.codeoxy.kicktv.network.dto.ClipDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.IOException

class ClipsRepositoryTest {

    private val webApi = mockk<KickWebApi>()
    private val repo = ClipsRepository(webApi)

    @Test
    fun `maps clips and prefers video_url over clip_url`() = runTest {
        coEvery { webApi.getChannelClips("elraenn", null) } returns ChannelClipsResponse(
            clips = listOf(
                ClipDto(id = "clip_1", title = "Ace round", video_url = "https://clips/1.mp4", clip_url = "https://clips/1", duration = 30, view_count = 900),
                ClipDto(id = "", title = "Broken entry, no id"),
            ),
            nextCursor = "abc",
        )

        val page = repo.getChannelClips("elraenn")!!

        assertEquals(1, page.clips.size)
        assertEquals("clip_1", page.clips.first().id)
        assertEquals("https://clips/1.mp4", page.clips.first().videoUrl)
        assertEquals("abc", page.nextCursor)
    }

    @Test
    fun `returns null on failure so the profile tab is hidden`() = runTest {
        coEvery { webApi.getChannelClips("elraenn", null) } throws IOException("boom")

        assertNull(repo.getChannelClips("elraenn"))
    }
}
