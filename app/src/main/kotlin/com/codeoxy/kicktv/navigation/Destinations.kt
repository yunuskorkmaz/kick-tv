package com.codeoxy.kicktv.navigation

sealed class Destination(val route: String) {
    data object Home : Destination("home")
    data object Categories : Destination("categories")
    data object Favorites : Destination("favorites")
    data object Search : Destination("search")
    data object Settings : Destination("settings")
    data object Profile : Destination("profile/{slug}") {
        fun createRoute(slug: String) = "profile/$slug"
    }
    data object LivePlayer : Destination("live/{playbackUrl}") {
        fun createRoute(playbackUrl: String) =
            "live/${java.net.URLEncoder.encode(playbackUrl, "UTF-8")}"
    }
}
