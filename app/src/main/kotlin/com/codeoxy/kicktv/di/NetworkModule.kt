package com.codeoxy.kicktv.di

import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import com.codeoxy.kicktv.BuildConfig
import com.codeoxy.kicktv.network.GitHubApi
import com.codeoxy.kicktv.network.buildKickCdnHttpClient
import com.codeoxy.kicktv.network.KickWebApi
import com.jakewharton.retrofit2.converter.kotlinx.serialization.asConverterFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import javax.inject.Qualifier
import javax.inject.Singleton

/** The CDN client — see [buildKickCdnHttpClient]; not the one Kick's web API uses. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class KickCdnClient

private const val WEB_BASE_URL = "https://kick.com/"
private const val GITHUB_API_BASE_URL = "https://api.github.com/"

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    // Logging is debug-only: in release it would build a log line for every
    // request on a device nobody is watching logcat on.
    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient =
        OkHttpClient.Builder()
            .apply {
                val token = BuildConfig.GITHUB_UPDATE_TOKEN
                if (token.isNotBlank()) {
                    addInterceptor(githubAuthInterceptor(token))
                }
                if (BuildConfig.DEBUG) {
                    addInterceptor(
                        HttpLoggingInterceptor().apply {
                            level = HttpLoggingInterceptor.Level.BASIC
                            redactHeader("Authorization")
                        },
                    )
                }
            }
            .build()

    // One instance for images and video alike: same hosts, same hotlink
    // headers, same tolerance for a stale OCSP staple, one connection pool.
    @Provides
    @Singleton
    @KickCdnClient
    fun provideKickCdnHttpClient(): OkHttpClient = buildKickCdnHttpClient()

    /**
     * What Media3 fetches playlists and segments through. Without it the
     * player uses its own HTTP stack, which fails the CDN's certificate on a
     * box whose clock has drifted — pictures load, video never starts.
     */
    @Provides
    @Singleton
    fun provideMediaHttpDataSourceFactory(
        @KickCdnClient client: OkHttpClient,
    ): HttpDataSource.Factory = OkHttpDataSource.Factory(client)

    // coerceInputValues: undocumented endpoints may send explicit nulls for
    // fields we model as non-null-with-default — coerce instead of throwing.
    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    @Provides
    @Singleton
    fun provideKickWebApi(client: OkHttpClient, json: Json): KickWebApi =
        Retrofit.Builder()
            .baseUrl(WEB_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(KickWebApi::class.java)

    // Separate host from everything else in the app: this one serves the
    // app's own release metadata, not Kick content.
    @Provides
    @Singleton
    fun provideGitHubApi(client: OkHttpClient, json: Json): GitHubApi =
        Retrofit.Builder()
            .baseUrl(GITHUB_API_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(GitHubApi::class.java)
}

/** Only GitHub sees this; Kick requests stay credential-free. */
private fun githubAuthInterceptor(token: String) = Interceptor { chain ->
    val request = chain.request()
    val host = request.url.host
    if (host != "api.github.com" && host != "github.com") {
        return@Interceptor chain.proceed(request)
    }
    chain.proceed(
        request.newBuilder()
            .header("Authorization", "Bearer $token")
            .build(),
    )
}
