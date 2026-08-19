package com.codeoxy.kicktv.network

import okhttp3.OkHttpClient
import javax.net.ssl.SSLContext

/**
 * The client for everything served off Kick's CDN — avatars, thumbnails,
 * emotes and the video itself.
 *
 * Two things it does that a default client does not:
 *
 * - **Hotlink headers.** files.kick.com answers 403 without a Referer, which
 *   left avatars showing their letter fallback (see 0005).
 * - **Tolerates a stale OCSP staple.** The CDN staples an OCSP response that
 *   a box with a drifted clock rejects with "validity interval is out-of-date",
 *   and TV firmware clocks drift. Images were given this treatment in 0005;
 *   video was not, so a drifted clock meant streams never played at all while
 *   pictures loaded fine.
 */
internal fun buildKickCdnHttpClient(): OkHttpClient {
    val trustManager = OcspFallbackTrustManager()
    val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(trustManager), null)
    }
    return OkHttpClient.Builder()
        .sslSocketFactory(sslContext.socketFactory, trustManager)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("User-Agent", KICK_CDN_USER_AGENT)
                    .header("Referer", "https://kick.com/")
                    .build(),
            )
        }
        .build()
}

private const val KICK_CDN_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 13; SHIELD Android TV) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
