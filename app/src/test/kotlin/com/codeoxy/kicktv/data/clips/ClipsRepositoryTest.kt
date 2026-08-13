package com.codeoxy.kicktv.data.clips

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChannelClipsResponse
import com.codeoxy.kicktv.network.dto.ClipDto
import com.codeoxy.kicktv.network.dto.SingleClipResponse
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

    @Test
    fun `getClip unwraps the single-clip response`() = runTest {
        coEvery { webApi.getClip("clip_1") } returns SingleClipResponse(
            clip = ClipDto(
                id = "clip_1",
                title = "Ace round",
                video_url = "https://clips.kick.com/clips/07/clip_1/playlist.m3u8",
                duration = 86,
                view_count = 12,
            ),
        )

        val clip = repo.getClip("clip_1")

        assertEquals("clip_1", clip?.id)
        assertEquals("Ace round", clip?.title)
        assertEquals("https://clips.kick.com/clips/07/clip_1/playlist.m3u8", clip?.videoUrl)
        assertEquals(86, clip?.durationSeconds)
    }

    @Test
    fun `getClip returns null when the payload has no clip`() = runTest {
        coEvery { webApi.getClip("missing") } returns SingleClipResponse(clip = null)

        assertNull(repo.getClip("missing"))
    }

    @Test
    fun `getClip returns null on failure so the player can offer a retry`() = runTest {
        coEvery { webApi.getClip("clip_1") } throws IOException("boom")

        assertNull(repo.getClip("clip_1"))
    }
}
