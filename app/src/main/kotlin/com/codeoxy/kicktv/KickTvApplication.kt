package com.codeoxy.kicktv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import com.codeoxy.kicktv.di.KickCdnClient
import dagger.hilt.android.HiltAndroidApp
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class KickTvApplication : Application(), SingletonImageLoader.Factory {

    // The same client the player fetches video through: hotlink headers plus
    // tolerance for a stale OCSP staple. Injected rather than built here so
    // there is one of it (see NetworkModule).
    @Inject
    @KickCdnClient
    lateinit var cdnHttpClient: OkHttpClient

    // Still capped below Coil's default for low-RAM TV boxes, but not as hard
    // as 10%: a 5-column grid of thumbnails filled that in about a screenful,
    // so scrolling back up re-decoded everything it had just evicted. The
    // decode was costing more than the memory it saved.
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { cdnHttpClient }))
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
