package com.codeoxy.kicktv.network

import com.codeoxy.kicktv.network.dto.ChannelClipsResponse
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.ChatroomResponse
import com.codeoxy.kicktv.network.dto.EmoteSetDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.ChannelVideosResponse
import com.codeoxy.kicktv.network.dto.SearchResponse
import com.codeoxy.kicktv.network.dto.SingleClipResponse
import com.codeoxy.kicktv.network.dto.SubcategoriesResponse
import com.codeoxy.kicktv.network.dto.VodPlaybackDto
import com.codeoxy.kicktv.network.dto.VodPlaybackRequestDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface KickWebApi {
    @GET("stream/featured-livestreams/{lang}")
    suspend fun getFeaturedLivestreams(
        @Path("lang") lang: String = "tr",
        @Query("page") page: Int = 1,
    ): FeaturedLivestreamsResponse

    @GET("api/v1/channels/{slug}")
    suspend fun getChannel(@Path("slug") slug: String): ChannelDto

    // /api/v1/categories returns only the 6 top-level groups (Games, IRL, ...)
    // with no banner/viewer data — the browsable, card-friendly list the
    // design spec means by "kategoriler" is /api/v1/subcategories (verified
    // 2026-08-13: Laravel-paginated, item has slug/name/viewers/banner).
    @GET("api/v1/subcategories")
    suspend fun getSubcategories(@Query("page") page: Int = 1): SubcategoriesResponse

    // No category-livestreams endpoint is declared here on purpose: Kick has
    // no usable one. ?subcategory= is ignored by the featured feed, and the
    // /stream/livestreams variant that honours it serves only empty channels
    // (verified 2026-08-14). CategoriesRepository filters the featured feed
    // by category slug instead — see the comment on getCategoryLivestreams.

    @GET("api/v2/channels/{channel}/clips")
    suspend fun getChannelClips(
        @Path("channel") channel: String,
        @Query("cursor") cursor: String? = null,
    ): ChannelClipsResponse

    @GET("api/v2/clips/{clip}")
    suspend fun getClip(@Path("clip") clipId: String): SingleClipResponse

    // Past broadcasts. The channel payload's `previous_livestreams` is empty for
    // every channel (2026-12-02), and kick.com/api/v2/channels/{slug}/videos
    // lists uuids the playback endpoint 404s for (2026-12-15: 16 of 19), so the
    // list comes from the host the web player itself uses. It takes the numeric
    // channel id; the slug answers 400.
    @GET("https://web.kick.com/api/v1/channels/{channelId}/videos")
    suspend fun getChannelVideos(@Path("channelId") channelId: Int): ChannelVideosResponse

    // VOD playback, since Kick moved it off GET api/v1/video/{uuid} (that path
    // answers 404 for every uuid, 2026-12-14). Do not rebuild the HLS path from
    // thumbnail or IVS fragments: that skips the subscriber check this call makes.
    @POST("https://web.kick.com/api/v1/stream/{uuid}/playback")
    suspend fun getVodPlayback(
        @Path("uuid") uuid: String,
        @Body body: VodPlaybackRequestDto,
    ): VodPlaybackDto

    @GET("api/search")
    suspend fun search(@Query("searched_word") query: String): SearchResponse

    @GET("emotes/{channel}")
    suspend fun getChannelEmotes(@Path("channel") channel: String): List<EmoteSetDto>

    // No lightweight live-status endpoint is declared here on purpose:
    // api/v1/channels/{channel}/livestream answers 401 to this app for every
    // channel — live, offline, or nonexistent (measured 2026-08-19). Live
    // status comes from the full channel payload instead.

    // Verified live 2026-08-13: this path (not api/v2/channels/{c}/chatroom)
    // returns both the chatroom id and the channel's emote list in one call.
    @GET("api/v1/{channel}/chatroom")
    suspend fun getChatroom(@Path("channel") channel: String): ChatroomResponse
}
