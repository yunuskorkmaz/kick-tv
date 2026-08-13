package com.codeoxy.kicktv.network

import com.codeoxy.kicktv.network.dto.ChannelClipsResponse
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.ChatroomResponse
import com.codeoxy.kicktv.network.dto.EmoteSetDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.LatestVideoDto
import com.codeoxy.kicktv.network.dto.LivestreamStatusResponse
import com.codeoxy.kicktv.network.dto.SearchResponse
import com.codeoxy.kicktv.network.dto.SubcategoriesResponse
import com.codeoxy.kicktv.network.dto.VideoDetailDto
import retrofit2.http.GET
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

    // Live channels within a category reuse the featured-livestreams feed
    // filtered by subcategory slug (verified 2026-08-13: same Laravel-paginated
    // FeaturedLivestreamsResponse shape) — no separate category-detail-with-
    // livestreams endpoint exists.
    @GET("stream/featured-livestreams/{lang}")
    suspend fun getCategoryLivestreams(
        @Path("lang") lang: String = "tr",
        @Query("subcategory") subcategory: String,
        @Query("page") page: Int = 1,
    ): FeaturedLivestreamsResponse

    @GET("api/v2/channels/{channel}/clips")
    suspend fun getChannelClips(
        @Path("channel") channel: String,
        @Query("cursor") cursor: String? = null,
    ): ChannelClipsResponse

    @GET("api/v2/channels/{channel}/videos/latest")
    suspend fun getLatestVideos(@Path("channel") channel: String): List<LatestVideoDto>

    @GET("api/v1/video/{uuid}")
    suspend fun getVideoDetail(@Path("uuid") uuid: String): VideoDetailDto

    @GET("api/search")
    suspend fun search(@Query("searched_word") query: String): SearchResponse

    @GET("emotes/{channel}")
    suspend fun getChannelEmotes(@Path("channel") channel: String): List<EmoteSetDto>

    @GET("api/v1/channels/{channel}/livestream")
    suspend fun getLivestreamStatus(@Path("channel") channel: String): LivestreamStatusResponse

    // Verified live 2026-08-13: this path (not api/v2/channels/{c}/chatroom)
    // returns both the chatroom id and the channel's emote list in one call.
    @GET("api/v1/{channel}/chatroom")
    suspend fun getChatroom(@Path("channel") channel: String): ChatroomResponse
}
