package com.codeoxy.kicktv.data.categories

import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.BannerImageDto
import com.codeoxy.kicktv.network.dto.CategoryDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.LivestreamDto
import com.codeoxy.kicktv.network.dto.SubcategoriesResponse
import com.codeoxy.kicktv.network.dto.SubcategoryDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class CategoriesRepositoryTest {

    private val webApi = mockk<KickWebApi>()

    // The real repository, not a mock: the category list is the featured feed
    // filtered, so what it does with the feed is part of what is under test.
    private val repo = CategoriesRepository(webApi, ChannelsRepository(webApi))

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
    fun `getCategoryLivestreams keeps only the entries of the requested category`() = runTest {
        // Kick has no working category-livestreams endpoint, so the featured
        // feed is filtered by category slug instead.
        coEvery { webApi.getFeaturedLivestreams(page = 1) } returns FeaturedLivestreamsResponse(
            current_page = 1,
            data = listOf(
                LivestreamDto(
                    slug = "elraenn",
                    session_title = "Ranked climb",
                    viewer_count = 1800,
                    categories = listOf(CategoryDto(name = "Just Chatting", slug = "just-chatting")),
                ),
                LivestreamDto(
                    slug = "someone-else",
                    session_title = "Valorant grind",
                    viewer_count = 900,
                    categories = listOf(CategoryDto(name = "VALORANT", slug = "valorant")),
                ),
            ),
            next_page_url = null,
        )

        val page = repo.getCategoryLivestreams(slug = "just-chatting", page = 1)

        assertEquals(1, page.channels.size)
        assertEquals("elraenn", page.channels.first().slug)
        // The count the featured feed carries survives the filter — this is
        // the whole reason for going through it.
        assertEquals(1800, page.channels.first().viewerCount)
        assertEquals(false, page.hasNextPage)
    }

    @Test
    fun `getCategoryLivestreams returns an empty page when the category is absent`() = runTest {
        // A featured page can hold nothing from the chosen category; that is a
        // normal state, not an error. The paging source walks on to the next.
        coEvery { webApi.getFeaturedLivestreams(page = 2) } returns FeaturedLivestreamsResponse(
            current_page = 2,
            data = listOf(
                LivestreamDto(
                    slug = "someone-else",
                    session_title = "Valorant grind",
                    categories = listOf(CategoryDto(name = "VALORANT", slug = "valorant")),
                ),
            ),
            next_page_url = "https://kick.com/stream/featured-livestreams/tr?page=3",
        )

        val page = repo.getCategoryLivestreams(slug = "just-chatting", page = 2)

        assertEquals(emptyList<String>(), page.channels.map { it.slug })
        assertEquals(true, page.hasNextPage)
    }

    @Test
    fun `a category reads the feed page the home grid already fetched`() = runTest {
        coEvery { webApi.getFeaturedLivestreams(page = 1) } returns FeaturedLivestreamsResponse(
            current_page = 1,
            data = listOf(
                LivestreamDto(
                    slug = "elraenn",
                    session_title = "Ranked climb",
                    categories = listOf(CategoryDto(name = "Just Chatting", slug = "just-chatting")),
                ),
            ),
        )
        val channels = ChannelsRepository(webApi, nowMs = { 0L })
        val categories = CategoriesRepository(webApi, channels)

        channels.getFeaturedLivestreams(page = 1)
        val category = categories.getCategoryLivestreams(slug = "just-chatting", page = 1)

        assertEquals(listOf("elraenn"), category.channels.map { it.slug })
        coVerify(exactly = 1) { webApi.getFeaturedLivestreams(page = 1) }
    }
}
