package com.codeoxy.kicktv.network

import com.codeoxy.kicktv.network.dto.ChannelDto
import com.codeoxy.kicktv.network.dto.FeaturedLivestreamsResponse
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
}
