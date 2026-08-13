package com.codeoxy.kicktv.network

import com.codeoxy.kicktv.network.dto.CategoryDto
import com.codeoxy.kicktv.network.dto.ChannelClipsResponse
import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.ChatroomDto
import com.codeoxy.kicktv.network.dto.EmoteSetDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
import com.codeoxy.kicktv.network.dto.LatestVideoDto
import com.codeoxy.kicktv.network.dto.LivestreamStatusResponse
import com.codeoxy.kicktv.network.dto.SearchResponse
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

    @GET("api/v1/categories")
    suspend fun getCategories(): List<CategoryDto>

    @GET("api/v1/categories/{slug}")
    suspend fun getCategory(@Path("slug") slug: String): CategoryDto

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

    @GET("api/v2/channels/{channel}/chatroom")
    suspend fun getChatroom(@Path("channel") channel: String): ChatroomDto
}
