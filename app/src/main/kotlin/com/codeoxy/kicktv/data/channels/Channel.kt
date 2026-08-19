package com.codeoxy.kicktv.data.channels

import com.codeoxy.kicktv.data.videos.Video

data class LiveChannel(
    val slug: String,
    val title: String,
    val viewerCount: Int,
    val thumbnailUrl: String?,
    val categoryName: String?,
    val broadcasterName: String,
    val broadcasterAvatarUrl: String?,
    // The card shows one category name; the category screen filters the
    // featured feed on these, so a channel filed under more than one stays
    // findable under each.
    val categorySlugs: List<String> = emptyList(),
)

data class ChannelDetail(
    val slug: String,
    val username: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val followersCount: Int,
    val isLive: Boolean,
    val liveViewerCount: Int,
    val liveTitle: String?,
    val playbackUrl: String?,
)

data class LivestreamsPage(
    val channels: List<LiveChannel>,
    val currentPage: Int,
    val hasNextPage: Boolean,
)

/**
 * Everything one `api/v1/channels/{slug}` response carries that the profile
 * screen needs. Past broadcasts ride along on the same payload, so asking for
 * them separately meant fetching the whole (large) channel document twice.
 */
data class ChannelPage(
    val detail: ChannelDetail,
    val videos: List<Video>,
)

/**
 * The live half of a channel on its own: whether it is broadcasting, how many
 * are watching and under what title.
 *
 * The full channel document answers this too, but it drags every past
 * broadcast along with it — far too much to re-download every 30 seconds for
 * a viewer counter, or once per channel for a screen full of favourites.
 */
data class LiveStatus(
    val isLive: Boolean,
    val viewerCount: Int,
    val title: String?,
)
