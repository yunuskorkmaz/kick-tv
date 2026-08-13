package com.codeoxy.kicktv.data.search

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.SearchChannelDto
import com.codeoxy.kicktv.network.dto.SearchResponse
import com.codeoxy.kicktv.network.dto.SearchUserDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class SearchRepositoryTest {

    private val webApi = mockk<KickWebApi>()
    private val repo = SearchRepository(webApi)

    @Test
    fun `maps channel DTOs and drops entries without a slug`() = runTest {
        coEvery { webApi.search("xqc") } returns SearchResponse(
            channels = listOf(
                SearchChannelDto(
                    slug = "xqc",
                    followersCount = 1_100_331,
                    isLive = true,
                    user = SearchUserDto(username = "xQc", profilePic = "https://img/xqc.jpg"),
                ),
                SearchChannelDto(followersCount = 5, isLive = false),
            ),
        )

        val results = repo.search("xqc")

        assertEquals(1, results.size)
        val result = results.first()
        assertEquals("xqc", result.slug)
        assertEquals("xQc", result.username)
        assertEquals("https://img/xqc.jpg", result.avatarUrl)
        assertEquals(true, result.isLive)
        assertEquals(1_100_331, result.followersCount)
    }

    @Test
    fun `falls back to slug when the user object is missing a username`() = runTest {
        coEvery { webApi.search("test") } returns SearchResponse(
            channels = listOf(SearchChannelDto(slug = "test-channel")),
        )

        assertEquals("test-channel", repo.search("test").first().username)
    }

    @Test
    fun `propagates exception so the screen can show retry`() = runTest {
        coEvery { webApi.search("xqc") } throws IOException("boom")

        try {
            repo.search("xqc")
            fail("Expected IOException")
        } catch (e: IOException) {
            assertEquals("boom", e.message)
        }
    }
}
