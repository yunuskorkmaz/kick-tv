package com.codeoxy.kicktv.data.categories

import com.codeoxy.kicktv.network.KickWebApi
import io.mockk.coEvery
import io.mockk.mockk
import com.codeoxy.kicktv.network.dto.BannerImageDto
import com.codeoxy.kicktv.network.dto.CategoryDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class CategoriesRepositoryTest {

    private val webApi = mockk<KickWebApi>()
    private val repo = CategoriesRepository(webApi)

    @Test
    fun `maps catalog DTOs and drops entries without a slug`() = runTest {
        coEvery { webApi.getCategories() } returns listOf(
            CategoryDto(name = "Just Chatting", slug = "just-chatting", viewers = 120_000, banner = BannerImageDto(url = "https://img/banner.jpg")),
            CategoryDto(name = "Broken entry, no slug"),
        )

        val categories = repo.getCategories()

        assertEquals(1, categories.size)
        assertEquals("just-chatting", categories.first().slug)
        assertEquals("Just Chatting", categories.first().name)
        assertEquals("https://img/banner.jpg", categories.first().coverUrl)
        assertEquals(120_000, categories.first().totalViewers)
    }

    @Test
    fun `falls back to icon when banner is missing`() = runTest {
        coEvery { webApi.getCategories() } returns listOf(
            CategoryDto(name = "IRL", slug = "irl", icon = "https://img/icon.png"),
        )

        assertEquals("https://img/icon.png", repo.getCategories().first().coverUrl)
    }

    @Test
    fun `propagates exception so the screen can show retry`() = runTest {
        coEvery { webApi.getCategories() } throws IOException("boom")

        try {
            repo.getCategories()
            fail("Expected IOException")
        } catch (e: IOException) {
            assertEquals("boom", e.message)
        }
    }
}
