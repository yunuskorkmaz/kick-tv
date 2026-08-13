package com.codeoxy.kicktv.data.channels

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.CategoryDto
import com.codeoxy.kicktv.network.dto.ChannelClipsResponse
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.ChannelSummaryDto
import com.codeoxy.kicktv.network.dto.ChannelUserDto
import com.codeoxy.kicktv.network.dto.ChatroomResponse
import com.codeoxy.kicktv.network.dto.EmoteSetDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.LatestVideoDto
import com.codeoxy.kicktv.network.dto.LivestreamDto
import com.codeoxy.kicktv.network.dto.LivestreamStatusResponse
import com.codeoxy.kicktv.network.dto.SearchResponse
import com.codeoxy.kicktv.network.dto.SubcategoriesResponse
import com.codeoxy.kicktv.network.dto.ThumbnailDto
import com.codeoxy.kicktv.network.dto.VideoDetailDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class FakeWebApi(
    private val livestreamsResponse: FeaturedLivestreamsResponse? = null,
    private val channelDto: ChannelDto? = null,
    private val throwOnLivestreams: Boolean = false,
    private val throwOnChannel: Boolean = false,
) : KickWebApi {
    override suspend fun getFeaturedLivestreams(lang: String, page: Int): FeaturedLivestreamsResponse {
        if (throwOnLivestreams) throw java.io.IOException("boom")
        return livestreamsResponse!!
    }

    override suspend fun getChannel(slug: String): ChannelDto {
        if (throwOnChannel) throw java.io.IOException("boom")
        return channelDto!!
    }

    override suspend fun getSubcategories(page: Int): SubcategoriesResponse =
        throw UnsupportedOperationException()

    override suspend fun getCategoryLivestreams(lang: String, subcategory: String, page: Int): FeaturedLivestreamsResponse =
        throw UnsupportedOperationException()

    override suspend fun getChannelClips(channel: String, cursor: String?): ChannelClipsResponse =
        throw UnsupportedOperationException()

    override suspend fun getLatestVideos(channel: String): List<LatestVideoDto> =
        throw UnsupportedOperationException()

    override suspend fun getVideoDetail(uuid: String): VideoDetailDto =
        throw UnsupportedOperationException()

    override suspend fun search(query: String): SearchResponse =
        throw UnsupportedOperationException()

    override suspend fun getChannelEmotes(channel: String): List<EmoteSetDto> =
        throw UnsupportedOperationException()

    override suspend fun getLivestreamStatus(channel: String): LivestreamStatusResponse =
        throw UnsupportedOperationException()

    override suspend fun getChatroom(channel: String): ChatroomResponse =
        throw UnsupportedOperationException()
}

class ChannelsRepositoryTest {

    @Test
    fun `maps featured livestreams DTO into domain LiveChannel list`() = runTest {
        val dto = FeaturedLivestreamsResponse(
            current_page = 1,
            data = listOf(
                LivestreamDto(
                    slug = "elraenn",
                    session_title = "Ranked climb",
                    viewer_count = 1800,
                    thumbnail = ThumbnailDto(src = "https://img/thumb.jpg"),
                    categories = listOf(CategoryDto(name = "Valorant")),
                    channel = ChannelSummaryDto(slug = "elraenn", user = ChannelUserDto(username = "elraenn", profile_pic = "https://img/avatar.jpg")),
                )
            ),
            next_page_url = "https://kick.com/stream/featured-livestreams/tr?page=2",
        )
        val repo = ChannelsRepository(FakeWebApi(livestreamsResponse = dto))

        val page = repo.getFeaturedLivestreams(page = 1)

        assertEquals(1, page.channels.size)
        val channel = page.channels.first()
        assertEquals("elraenn", channel.slug)
        assertEquals("Ranked climb", channel.title)
        assertEquals(1800, channel.viewerCount)
        assertEquals("Valorant", channel.categoryName)
        assertEquals("elraenn", channel.broadcasterName)
        assertTrue(page.hasNextPage)
    }

    @Test
    fun `hasNextPage is false when next_page_url is null`() = runTest {
        val dto = FeaturedLivestreamsResponse(current_page = 3, data = emptyList(), next_page_url = null)
        val repo = ChannelsRepository(FakeWebApi(livestreamsResponse = dto))

        val page = repo.getFeaturedLivestreams(page = 3)

        assertFalse(page.hasNextPage)
    }

    @Test
    fun `getFeaturedLivestreams propagates exception when endpoint throws`() = runTest {
        val repo = ChannelsRepository(FakeWebApi(throwOnLivestreams = true))

        try {
            repo.getFeaturedLivestreams(page = 1)
            org.junit.Assert.fail("Expected IOException to be thrown")
        } catch (e: java.io.IOException) {
            assertEquals("boom", e.message)
        }
    }

    @Test
    fun `getChannelDetail returns null when endpoint throws`() = runTest {
        val repo = ChannelsRepository(FakeWebApi(throwOnChannel = true))

        val result = repo.getChannelDetail("elraenn")

        assertNull(result)
    }

    @Test
    fun `getChannelDetail maps DTO into domain ChannelDetail`() = runTest {
        val dto = ChannelDto(
            slug = "elraenn",
            playback_url = "https://stream/playlist.m3u8",
            followers_count = 412000,
            user = ChannelUserDto(username = "elraenn", profile_pic = "https://img/avatar.jpg"),
        )
        val repo = ChannelsRepository(FakeWebApi(channelDto = dto))

        val result = repo.getChannelDetail("elraenn")

        assertEquals("elraenn", result?.username)
        assertEquals(412000, result?.followersCount)
        assertEquals("https://stream/playlist.m3u8", result?.playbackUrl)
    }
}
