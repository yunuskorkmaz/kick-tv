package com.codeoxy.kicktv.navigation

import android.net.Uri

sealed class Destination(val route: String) {
    data object Home : Destination("home")
    data object Categories : Destination("categories")
    // The name rides along so the detail screen can show a heading without a
    // second request — the categories grid already has it. Encoded because
    // names carry spaces and punctuation ("Grand Theft Auto V").
    data object CategoryDetail : Destination("categories/{slug}?name={name}") {
        fun createRoute(slug: String, name: String) =
            "categories/$slug?name=${Uri.encode(name)}"
    }
    data object Favorites : Destination("favorites")
    data object Search : Destination("search")
    data object Settings : Destination("settings")
    data object Sync : Destination("settings/sync")
    data object UpdateServer : Destination("settings/update-server")
    data object Profile : Destination("profile/{slug}") {
        fun createRoute(slug: String) = "profile/$slug"
    }
    // The player resolves playback_url itself from the slug, so no URL ever has
    // to travel through a nav route (signed CDN URLs don't survive that intact).
    data object LivePlayer : Destination("live/{slug}") {
        fun createRoute(slug: String) = "live/$slug"
    }
    // Same reasoning: the VOD player resolves its own source from the uuid.
    data object VodPlayer : Destination("vod/{uuid}") {
        fun createRoute(uuid: String) = "vod/$uuid"
    }
    data object ClipPlayer : Destination("clip/{clipId}") {
        fun createRoute(clipId: String) = "clip/$clipId"
    }
}
