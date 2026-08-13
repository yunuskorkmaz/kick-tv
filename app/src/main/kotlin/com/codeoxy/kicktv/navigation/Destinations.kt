package com.codeoxy.kicktv.navigation

sealed class Destination(val route: String) {
    data object Home : Destination("home")
    data object Categories : Destination("categories")
    data object CategoryDetail : Destination("categories/{slug}") {
        fun createRoute(slug: String) = "categories/$slug"
    }
    data object Favorites : Destination("favorites")
    data object Search : Destination("search")
    data object Settings : Destination("settings")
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
