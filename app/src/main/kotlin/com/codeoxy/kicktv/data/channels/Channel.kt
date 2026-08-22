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
    /**
     * What the stream is filed under right now — a game, or Just Chatting.
     * Worth showing and worth re-reading: a broadcaster who starts in one
     * game and moves to another does not restart the stream, so a category
     * read once at open is wrong an hour later.
     */
    val liveCategoryName: String?,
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
 * What asking Kick about a channel came back with.
 *
 * [NotFound] and [Unavailable] are different answers and the difference is
 * the whole point: a channel that was renamed or closed its account answers
 * 404 forever, while a channel we simply could not reach right now is fine
 * and will answer next time. Treating the first as the second leaves a
 * favourite that can never be opened and never be removed.
 */
sealed interface ChannelLookup {
    data class Found(val detail: ChannelDetail) : ChannelLookup

    /** The slug does not resolve — renamed, or the account is gone. */
    data object NotFound : ChannelLookup

    /** Network, server, or anything else that may pass. */
    data object Unavailable : ChannelLookup
}

