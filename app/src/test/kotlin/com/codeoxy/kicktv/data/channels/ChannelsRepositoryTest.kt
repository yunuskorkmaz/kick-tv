package com.codeoxy.kicktv.data.channels

import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.CategoryDto
import com.codeoxy.kicktv.network.dto.ChannelClipsResponse
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.ChannelVideoDto
import com.codeoxy.kicktv.network.dto.ChannelVideosResponse
import com.codeoxy.kicktv.network.dto.VodPlaybackDto
import com.codeoxy.kicktv.network.dto.VodPlaybackRequestDto
import com.codeoxy.kicktv.network.dto.ChannelSummaryDto
import com.codeoxy.kicktv.network.dto.ChannelUserDto
import com.codeoxy.kicktv.network.dto.ChatroomResponse
import com.codeoxy.kicktv.network.dto.EmoteSetDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.LivestreamDto
import com.codeoxy.kicktv.network.dto.LivestreamStatusDto
import com.codeoxy.kicktv.network.dto.SearchResponse
import com.codeoxy.kicktv.network.dto.SingleClipResponse
import com.codeoxy.kicktv.network.dto.SubcategoriesResponse
import com.codeoxy.kicktv.network.dto.ThumbnailDto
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
    private val videos: List<ChannelVideoDto>? = emptyList(),
) : KickWebApi {
    var featuredCalls = 0
        private set

    override suspend fun getFeaturedLivestreams(lang: String, page: Int): FeaturedLivestreamsResponse {
        featuredCalls++
        if (throwOnLivestreams) throw java.io.IOException("boom")
        return livestreamsResponse!!
    }

    override suspend fun getChannel(slug: String): ChannelDto {
        if (throwOnChannel) throw java.io.IOException("boom")
        return channelDto!!
    }

    override suspend fun getSubcategories(page: Int): SubcategoriesResponse =
        throw UnsupportedOperationException()

    override suspend fun getChannelClips(channel: String, cursor: String?): ChannelClipsResponse =
        throw UnsupportedOperationException()

    override suspend fun getClip(clipId: String): SingleClipResponse =
        throw UnsupportedOperationException()

    var requestedChannelId: Int? = null

    override suspend fun getChannelVideos(channelId: Int): ChannelVideosResponse {
        requestedChannelId = channelId
        return ChannelVideosResponse(data = videos ?: throw java.io.IOException("boom"))
    }

    override suspend fun getVodPlayback(uuid: String, body: VodPlaybackRequestDto): VodPlaybackDto =
        throw UnsupportedOperationException()

    override suspend fun search(query: String): SearchResponse =
        throw UnsupportedOperationException()

    override suspend fun getChannelEmotes(channel: String): List<EmoteSetDto> =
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
                    channel = ChannelSummaryDto(slug = "elraenn", user = ChannelUserDto(username = "elraenn", profilepic = "https://img/avatar.jpg")),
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
        assertEquals("https://img/avatar.jpg", channel.broadcasterAvatarUrl)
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
    fun `getChannelPage maps past broadcasts from the videos endpoint by channel id`() = runTest {
        val api = FakeWebApi(
            channelDto = ChannelDto(id = 42, slug = "elraenn"),
            videos = listOf(
                ChannelVideoDto(id = "u1", title = "VOD", duration = 90),
                ChannelVideoDto(title = "no uuid"),
            ),
        )
        val videos = ChannelsRepository(api).getChannelPage("elraenn")!!.videos!!
        assertEquals(42, api.requestedChannelId)
        assertEquals(listOf("u1"), videos.map { it.uuid })
        assertEquals("VOD", videos.single().title)
        assertEquals(90, videos.single().durationSeconds)
    }

    @Test
    fun `getChannelPage keeps the channel when past broadcasts fail`() = runTest {
        val repo = ChannelsRepository(FakeWebApi(channelDto = ChannelDto(slug = "elraenn"), videos = null))
        val page = repo.getChannelPage("elraenn")!!
        assertEquals("elraenn", page.detail.slug)
        assertNull(page.videos)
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
        assertEquals("https://img/avatar.jpg", result?.avatarUrl)
        assertEquals("https://stream/playlist.m3u8", result?.playbackUrl)
    }

    @Test
    fun `getChannelDetail reads what the stream is filed under`() = runTest {
        val dto = ChannelDto(
            slug = "maj3r",
            livestream = LivestreamStatusDto(
                is_live = true,
                viewer_count = 3920,
                session_title = "EWC 2026",
                categories = listOf(CategoryDto(name = "Counter-Strike 2", slug = "counter-strike-2")),
            ),
        )
        val repo = ChannelsRepository(FakeWebApi(channelDto = dto))

        assertEquals("Counter-Strike 2", repo.getChannelDetail("maj3r")?.liveCategoryName)
    }

    @Test
    fun `an offline channel is filed under nothing`() = runTest {
        val repo = ChannelsRepository(FakeWebApi(channelDto = ChannelDto(slug = "elraenn")))

        assertNull(repo.getChannelDetail("elraenn")?.liveCategoryName)
    }

    @Test
    fun `a blank category name is treated as none rather than shown empty`() = runTest {
        val dto = ChannelDto(
            slug = "maj3r",
            livestream = LivestreamStatusDto(is_live = true, categories = listOf(CategoryDto(name = ""))),
        )
        val repo = ChannelsRepository(FakeWebApi(channelDto = dto))

        assertNull(repo.getChannelDetail("maj3r")?.liveCategoryName)
    }

    @Test
    fun `a page fetched moments ago is served from memory`() = runTest {
        val webApi = FakeWebApi(livestreamsResponse = oneEntryFeed())
        val repo = ChannelsRepository(webApi, nowMs = { 0L })

        repo.getFeaturedLivestreams(page = 1)
        val second = repo.getFeaturedLivestreams(page = 1)

        assertEquals(1, webApi.featuredCalls)
        assertEquals("elraenn", second.channels.single().slug)
    }

    @Test
    fun `a page older than the cache window is fetched again`() = runTest {
        val webApi = FakeWebApi(livestreamsResponse = oneEntryFeed())
        var now = 0L
        val repo = ChannelsRepository(webApi, nowMs = { now })

        repo.getFeaturedLivestreams(page = 1)
        now = 61_000L
        repo.getFeaturedLivestreams(page = 1)

        assertEquals(2, webApi.featuredCalls)
    }

    @Test
    fun `dropFeaturedCache sends the next read back to the network`() = runTest {
        val webApi = FakeWebApi(livestreamsResponse = oneEntryFeed())
        val repo = ChannelsRepository(webApi, nowMs = { 0L })

        repo.getFeaturedLivestreams(page = 1)
        repo.dropFeaturedCache()
        repo.getFeaturedLivestreams(page = 1)

        assertEquals(2, webApi.featuredCalls)
    }

    @Test
    fun `the cache holds a bounded number of pages`() = runTest {
        val webApi = FakeWebApi(livestreamsResponse = oneEntryFeed())
        val repo = ChannelsRepository(webApi, nowMs = { 0L })

        // Nine pages into an eight-page cache: page 1 is the one evicted.
        repeat(9) { index -> repo.getFeaturedLivestreams(page = index + 1) }
        repo.getFeaturedLivestreams(page = 9)
        repo.getFeaturedLivestreams(page = 1)

        assertEquals(10, webApi.featuredCalls)
    }

    private fun oneEntryFeed() = FeaturedLivestreamsResponse(
        current_page = 1,
        data = listOf(
            LivestreamDto(
                slug = "elraenn",
                session_title = "Ranked climb",
                viewer_count = 1800,
                categories = listOf(CategoryDto(name = "Just Chatting", slug = "just-chatting")),
            ),
        ),
    )
}
