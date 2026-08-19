package com.codeoxy.kicktv.data.channels

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.LivestreamDto
import com.codeoxy.kicktv.data.videos.toVideo
import javax.inject.Inject

class ChannelsRepository @Inject constructor(
    private val webApi: KickWebApi,
) {
    /**
     * Throws on failure — paging errors are surfaced via Paging's LoadResult.Error
     * (see [com.codeoxy.kicktv.feature.home.LiveChannelsPagingSource]), which lets
     * HomeScreen render a retry UI instead of silently showing an empty grid.
     */
    suspend fun getFeaturedLivestreams(page: Int): LivestreamsPage {
        val response = webApi.getFeaturedLivestreams(page = page)
        return LivestreamsPage(
            channels = response.data.map { it.toDomain() },
            currentPage = response.current_page,
            hasNextPage = response.next_page_url != null,
        )
    }

    suspend fun getChannelDetail(slug: String): ChannelDetail? = try {
        webApi.getChannel(slug).toDomain()
    } catch (e: Exception) {
        Log.w("ChannelsRepository", "Failed to load channel detail for $slug", e)
        null
    }

    /**
     * Live status only, from the lightweight livestream endpoint. Returns
     * null on failure — every caller (viewer counter, favourites list) treats
     * a missing status as "can't tell right now" rather than an error screen.
     *
     * A channel that is offline answers with an empty payload, which is an
     * answer and not a failure: that maps to a not-live status.
     */
    suspend fun getLiveStatus(slug: String): LiveStatus? = try {
        val live = webApi.getLivestreamStatus(slug).data
        LiveStatus(
            isLive = live?.is_live ?: false,
            viewerCount = live?.viewer_count ?: 0,
            title = live?.session_title,
        )
    } catch (e: Exception) {
        Log.w("ChannelsRepository", "Failed to load live status for $slug", e)
        null
    }

    /**
     * Detail plus past broadcasts from a single request. Both live in the same
     * payload, so the profile screen must not ask for them one at a time —
     * that fetched the whole channel document twice per open.
     */
    suspend fun getChannelPage(slug: String): ChannelPage? = try {
        val dto = webApi.getChannel(slug)
        ChannelPage(
            detail = dto.toDomain(),
            videos = dto.previous_livestreams.mapNotNull { it.toVideo() },
        )
    } catch (e: Exception) {
        Log.w("ChannelsRepository", "Failed to load channel page for $slug", e)
        null
    }
}

// Internal (not private) — reused by CategoriesRepository, which maps the
// same featured-livestreams shape filtered by subcategory.
internal fun LivestreamDto.toDomain() = LiveChannel(
    slug = channel?.slug ?: slug,
    title = session_title,
    viewerCount = viewer_count,
    thumbnailUrl = thumbnail?.src,
    categoryName = categories.firstOrNull()?.name,
    broadcasterName = channel?.user?.username ?: slug,
    broadcasterAvatarUrl = channel?.user?.avatarUrl,
)

private fun ChannelDto.toDomain() = ChannelDetail(
    slug = slug,
    username = user?.username ?: slug,
    avatarUrl = user?.avatarUrl,
    bannerUrl = banner_image?.url,
    followersCount = followers_count,
    isLive = livestream?.is_live ?: false,
    liveViewerCount = livestream?.viewer_count ?: 0,
    liveTitle = livestream?.session_title,
    playbackUrl = playback_url,
)
