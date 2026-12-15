package com.codeoxy.kicktv.data.videos

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.VodPlaybackDto
import com.codeoxy.kicktv.network.dto.VodPlaybackRequestDto
import com.codeoxy.kicktv.network.dto.VodPlaybackUrlsDto
import com.codeoxy.kicktv.network.dto.VodSessionDto
import com.codeoxy.kicktv.network.dto.vodPlaybackRequest
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VideosRepositoryTest {

    private val api = mockk<KickWebApi>()
    private val repository = VideosRepository(api)

    @Test
    fun `a playback answer with a vod address is playable and carries the title`() = runTest {
        coEvery { api.getVodPlayback("u1", any()) } returns VodPlaybackDto(
            playback_url = VodPlaybackUrlsDto(vod = "https://web.kick.com/api/v1/stream/manifest.m3u8?init=t"),
            video_session = VodSessionDto(video_title = "Final izliyoruz"),
        )

        val result = repository.getVideoSource("u1") as VideoSourceResult.Playable

        assertEquals("https://web.kick.com/api/v1/stream/manifest.m3u8?init=t", result.source.hlsUrl)
        assertEquals("Final izliyoruz", result.source.title)
        assertEquals("u1", result.source.uuid)
    }

    @Test
    fun `a missing title falls back to a generic one`() = runTest {
        coEvery { api.getVodPlayback("u1", any()) } returns VodPlaybackDto(
            playback_url = VodPlaybackUrlsDto(vod = "https://x/manifest.m3u8"),
        )

        val result = repository.getVideoSource("u1") as VideoSourceResult.Playable

        assertEquals("Geçmiş yayın", result.source.title)
    }

    @Test
    fun `an empty vod address means subscribers only`() = runTest {
        coEvery { api.getVodPlayback("u1", any()) } returns VodPlaybackDto(
            playback_url = VodPlaybackUrlsDto(vod = ""),
        )

        assertEquals(VideoSourceResult.SubscribersOnly, repository.getVideoSource("u1"))
    }

    @Test
    fun `a request that throws fails soft instead of crashing the screen`() = runTest {
        coEvery { api.getVodPlayback("u1", any()) } throws java.io.IOException("boom")

        assertEquals(VideoSourceResult.Failed, repository.getVideoSource("u1"))
    }

    @Test
    fun `the request body keeps every field the web player sends`() {
        // The app's Json does not encode defaults; this pins that the body is
        // not silently thinned to {} or loses non_personalised_ads.
        val body = Json { ignoreUnknownKeys = true }.encodeToString<VodPlaybackRequestDto>(vodPlaybackRequest())

        assertEquals(
            """{"video_player":{"player":{}},"video_session":{},"user_session":{"non_personalised_ads":true}}""",
            body,
        )
        assertTrue(body.contains("non_personalised_ads"))
    }
}
