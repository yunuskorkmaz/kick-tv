package com.codeoxy.kicktv.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.feature.home.HomeScreen
import com.codeoxy.kicktv.feature.player.LivePlayerScreen
import com.codeoxy.kicktv.feature.profile.ProfileScreen

@Composable
fun KickNavHost() {
    val navController: NavHostController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isPlayerRoute = currentRoute?.startsWith("live/") == true

    Row(Modifier.fillMaxSize().background(KickColors.Background)) {
        if (!isPlayerRoute) {
            NavRail(currentRoute = currentRoute) { destination ->
                navController.navigate(destination.route) {
                    popUpTo(navController.graph.startDestinationId) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        NavHost(navController = navController, startDestination = Destination.Home.route, modifier = Modifier.fillMaxSize()) {
            composable(Destination.Home.route) {
                HomeScreen(onChannelClick = { slug ->
                    navController.navigate(Destination.Profile.createRoute(slug))
                })
            }
            composable(Destination.Categories.route) {
                PlaceholderScreen("Kategoriler — Faz 2")
            }
            composable(Destination.Favorites.route) {
                PlaceholderScreen("Favoriler — Faz 2")
            }
            composable(Destination.Search.route) {
                PlaceholderScreen("Arama — Faz 2")
            }
            composable(Destination.Settings.route) {
                PlaceholderScreen("Ayarlar — Faz 2")
            }
            composable(Destination.Profile.route) { entry ->
                val slug = entry.arguments?.getString("slug").orEmpty()
                ProfileScreen(
                    slug = slug,
                    onWatchLive = { playbackUrl ->
                        navController.navigate(Destination.LivePlayer.createRoute(playbackUrl))
                    },
                )
            }
            composable(Destination.LivePlayer.route) { entry ->
                val encodedUrl = entry.arguments?.getString("playbackUrl").orEmpty()
                val playbackUrl = String(java.util.Base64.getUrlDecoder().decode(encodedUrl), Charsets.UTF_8)
                LivePlayerScreen(playbackUrl = playbackUrl)
            }
        }
    }
}

@Composable
private fun PlaceholderScreen(label: String) {
    Text(label, color = KickColors.TextSecondary)
}
