package com.codeoxy.kicktv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.codeoxy.kicktv.network.OcspFallbackTrustManager
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.net.ssl.SSLContext

@HiltAndroidApp
class KickTvApplication : Application(), SingletonImageLoader.Factory {

    // files.kick.com hotlink-protects avatars; the default OkHttp client
    // sends no Referer and the image 403s, leaving the letter fallback.
    // OCSP fallback: emulator/TV clocks drift and Kick's CDN staple then
    // fails chain validation even though the cert is still good.
    private val imageHttpClient: OkHttpClient by lazy {
        val trustManager = OcspFallbackTrustManager()
        val sslContext = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(trustManager), null)
        }
        OkHttpClient.Builder()
            .sslSocketFactory(sslContext.socketFactory, trustManager)
            .addInterceptor { chain ->
                chain.proceed(
                    chain.request().newBuilder()
                        .header("User-Agent", IMAGE_USER_AGENT)
                        .header("Referer", "https://kick.com/")
                        .build(),
                )
            }
            .build()
    }

    // Still capped below Coil's default for low-RAM TV boxes, but not as hard
    // as 10%: a 5-column grid of thumbnails filled that in about a screenful,
    // so scrolling back up re-decoded everything it had just evicted. The
    // decode was costing more than the memory it saved.
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageHttpClient }))
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            // Coil already keeps a disk cache without being asked (measured
            // 2026-08-19: one screenful of Home left 24 images, ~1.1 MB, in
            // cache/coil3_disk_cache). What it does not do is know how little
            // storage a TV box has — its default ceiling is far larger than
            // this app will ever need, so the cap is stated rather than left
            // to the library.
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve(IMAGE_DISK_CACHE_DIR))
                    .maxSizeBytes(IMAGE_DISK_CACHE_BYTES)
                    .build()
            }
            .build()
}

private const val IMAGE_DISK_CACHE_DIR = "image_cache"

// 64 MB holds several screens of thumbnails plus every avatar and emote a
// session touches, on a device whose whole internal storage may be 8 GB.
private const val IMAGE_DISK_CACHE_BYTES = 64L * 1024 * 1024

private const val IMAGE_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 13; SHIELD Android TV) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"
