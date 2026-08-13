package com.codeoxy.kicktv.data.categories

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.BannerImageDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.LivestreamDto
import com.codeoxy.kicktv.network.dto.SubcategoriesResponse
import com.codeoxy.kicktv.network.dto.SubcategoryDto
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class CategoriesRepositoryTest {

    private val webApi = mockk<KickWebApi>()
    private val repo = CategoriesRepository(webApi)

    @Test
    fun `maps subcategory DTOs and drops entries without a slug`() = runTest {
        coEvery { webApi.getSubcategories(page = 1) } returns SubcategoriesResponse(
            current_page = 1,
            data = listOf(
                SubcategoryDto(name = "Just Chatting", slug = "just-chatting", viewers = 120_000, banner = BannerImageDto(url = "https://img/banner.jpg")),
                SubcategoryDto(name = "Broken entry, no slug"),
            ),
            next_page_url = "https://kick.com/api/v1/subcategories?page=2",
        )

        val page = repo.getSubcategories(page = 1)

        assertEquals(1, page.categories.size)
        val category = page.categories.first()
        assertEquals("just-chatting", category.slug)
        assertEquals("Just Chatting", category.name)
        assertEquals("https://img/banner.jpg", category.coverUrl)
        assertEquals(120_000, category.totalViewers)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun `hasNextPage is false when next_page_url is null`() = runTest {
        coEvery { webApi.getSubcategories(page = 2) } returns SubcategoriesResponse(
            current_page = 2,
            data = emptyList(),
            next_page_url = null,
        )

        assertEquals(false, repo.getSubcategories(page = 2).hasNextPage)
    }

    @Test
    fun `getSubcategories propagates exception so the screen can show retry`() = runTest {
        coEvery { webApi.getSubcategories(page = 1) } throws IOException("boom")

        try {
            repo.getSubcategories(page = 1)
            fail("Expected IOException")
        } catch (e: IOException) {
            assertEquals("boom", e.message)
        }
    }

    @Test
    fun `getCategoryLivestreams maps the featured-livestreams shape filtered by subcategory`() = runTest {
        coEvery { webApi.getCategoryLivestreams(lang = "tr", subcategory = "just-chatting", page = 1) } returns FeaturedLivestreamsResponse(
            current_page = 1,
            data = listOf(LivestreamDto(slug = "elraenn", session_title = "Ranked climb", viewer_count = 1800)),
            next_page_url = null,
        )

        val page = repo.getCategoryLivestreams(slug = "just-chatting", page = 1)

        assertEquals(1, page.channels.size)
        assertEquals("elraenn", page.channels.first().slug)
        assertEquals(false, page.hasNextPage)
    }
}
