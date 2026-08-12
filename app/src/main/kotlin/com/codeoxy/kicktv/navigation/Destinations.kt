package com.codeoxy.kicktv.navigation

import java.util.Base64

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
        // Base64-URL-safe encoding: the alphabet has no '/', '%', or '+', so it survives
        // as a single path segment untouched by Nav's internal decode (unlike form-encoded
        // URLEncoder output, which corrupts signed CDN URLs containing '%' or '+').
        fun createRoute(playbackUrl: String) =
            "live/${Base64.getUrlEncoder().withoutPadding().encodeToString(playbackUrl.toByteArray(Charsets.UTF_8))}"
    }
}
