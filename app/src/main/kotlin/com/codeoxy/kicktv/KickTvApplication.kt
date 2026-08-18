package com.codeoxy.kicktv

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class KickTvApplication : Application(), SingletonImageLoader.Factory {

    // Still capped below Coil's default for low-RAM TV boxes, but not as hard
    // as 10%: a 5-column grid of thumbnails filled that in about a screenful,
    // so scrolling back up re-decoded everything it had just evicted. The
    // decode was costing more than the memory it saved.
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .build()
}
