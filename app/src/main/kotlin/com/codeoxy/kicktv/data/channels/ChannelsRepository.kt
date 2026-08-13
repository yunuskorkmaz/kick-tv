package com.codeoxy.kicktv.data.channels

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.LivestreamDto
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
    broadcasterAvatarUrl = channel?.user?.profile_pic,
)

private fun ChannelDto.toDomain() = ChannelDetail(
    slug = slug,
    username = user?.username ?: slug,
    avatarUrl = user?.profile_pic,
    bannerUrl = banner_image?.url,
    followersCount = followers_count,
    isLive = livestream?.is_live ?: false,
    liveViewerCount = livestream?.viewer_count ?: 0,
    liveTitle = livestream?.session_title,
    playbackUrl = playback_url,
)
