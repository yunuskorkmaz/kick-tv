package com.codeoxy.kicktv.data.channels

import android.util.Log
import com.codeoxy.kicktv.network.KickWebApi
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.LivestreamDto
import com.codeoxy.kicktv.data.videos.Video
import com.codeoxy.kicktv.data.videos.toVideo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import retrofit2.HttpException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

// Long enough that opening a category right after browsing home is served
// from memory, short enough that a live feed is never stale on screen.
private const val HTTP_NOT_FOUND = 404

private const val FEATURED_CACHE_TTL_MS = 60_000L

// Roughly the depth a user scrolls before losing interest; the cap is what
// keeps a long session from holding the whole feed in memory.
private const val FEATURED_CACHE_MAX_PAGES = 8

class ChannelsRepository @Inject constructor(
    private val webApi: KickWebApi,
    // Overridable so cache expiry can be tested without waiting a minute.
    private val nowMs: () -> Long = System::currentTimeMillis,
) {
    private val featuredMutex = Mutex()
    private val featuredPages = LinkedHashMap<Int, CachedFeaturedPage>()

    /**
     * Throws on failure — paging errors are surfaced via Paging's LoadResult.Error
     * (see [com.codeoxy.kicktv.feature.home.LiveChannelsPagingSource]), which lets
     * HomeScreen render a retry UI instead of silently showing an empty grid.
     */
    suspend fun getFeaturedLivestreams(page: Int): LivestreamsPage {
        cachedFeatured(page)?.let { return it }

        val response = webApi.getFeaturedLivestreams(page = page)
        val fetched = LivestreamsPage(
            channels = response.data.map { it.toDomain() },
            currentPage = response.current_page,
            hasNextPage = response.next_page_url != null,
        )
        // Keyed by the page we asked for, not the one the response reports:
        // a feed that answers with a different current_page must not be
        // filed under a key nobody will look up.
        storeFeatured(key = page, page = fetched)
        return fetched
    }

    /**
     * Drops the cached pages so the next read goes to the network. Pressing
     * Home while already on Home means "show me what is live now", and a
     * cache that answered that from a minute ago would make the button look
     * broken.
     */
    suspend fun dropFeaturedCache() {
        featuredMutex.withLock { featuredPages.clear() }
    }

    private suspend fun cachedFeatured(page: Int): LivestreamsPage? = featuredMutex.withLock {
        val cached = featuredPages[page] ?: return@withLock null
        if (nowMs() - cached.fetchedAtMs > FEATURED_CACHE_TTL_MS) {
            featuredPages.remove(page)
            null
        } else {
            cached.page
        }
    }

    private suspend fun storeFeatured(key: Int, page: LivestreamsPage) = featuredMutex.withLock {
        featuredPages[key] = CachedFeaturedPage(page, nowMs())
        while (featuredPages.size > FEATURED_CACHE_MAX_PAGES) {
            featuredPages.remove(featuredPages.keys.first())
        }
    }

    suspend fun getChannelDetail(slug: String): ChannelDetail? =
        (lookupChannel(slug) as? ChannelLookup.Found)?.detail

    /**
     * The same request as [getChannelDetail], but it says *why* there is no
     * channel. Favourites need that: a 404 means the slug is gone for good
     * and the row has to offer a way out, while anything else is worth
     * showing from the cached snapshot and trying again later.
     */
    suspend fun lookupChannel(slug: String): ChannelLookup = try {
        ChannelLookup.Found(webApi.getChannel(slug).toDomain())
    } catch (e: HttpException) {
        if (e.code() == HTTP_NOT_FOUND) {
            Log.w("ChannelsRepository", "Channel $slug no longer exists", e)
            ChannelLookup.NotFound
        } else {
            Log.w("ChannelsRepository", "Failed to load channel detail for $slug", e)
            ChannelLookup.Unavailable
        }
    } catch (e: Exception) {
        Log.w("ChannelsRepository", "Failed to load channel detail for $slug", e)
        ChannelLookup.Unavailable
    }

    /**
     * Detail plus past broadcasts, fetched in parallel. The channel is the
     * primary content (null on failure → error state); past broadcasts are
     * optional, so their failure only hides the tab.
     */
    suspend fun getChannelPage(slug: String): ChannelPage? = coroutineScope {
        val videos = async { getChannelVideos(slug) }
        try {
            ChannelPage(detail = webApi.getChannel(slug).toDomain(), videos = videos.await())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ChannelsRepository", "Failed to load channel page for $slug", e)
            null
        }
    }

    private suspend fun getChannelVideos(slug: String): List<Video>? = try {
        webApi.getChannelVideos(slug).mapNotNull { it.toVideo() }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("ChannelsRepository", "Failed to load past broadcasts for $slug", e)
        null
    }
}

private class CachedFeaturedPage(val page: LivestreamsPage, val fetchedAtMs: Long)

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
    categorySlugs = categories.mapNotNull { it.slug },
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
    liveCategoryName = livestream?.categories?.firstOrNull()?.name?.takeIf { it.isNotBlank() },
    playbackUrl = playback_url,
)
