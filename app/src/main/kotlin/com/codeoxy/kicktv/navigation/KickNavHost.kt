package com.codeoxy.kicktv.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.codeoxy.kicktv.feature.settings.UpdateServerScreen
import com.codeoxy.kicktv.feature.sync.SyncScreen
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.feature.categories.CategoriesScreen
import com.codeoxy.kicktv.feature.categories.CategoryDetailScreen
import com.codeoxy.kicktv.feature.clip.ClipPlayerScreen
import com.codeoxy.kicktv.feature.favorites.FavoritesScreen
import com.codeoxy.kicktv.feature.home.HomeScreen
import com.codeoxy.kicktv.feature.player.LivePlayerScreen
import com.codeoxy.kicktv.feature.profile.ProfileScreen
import com.codeoxy.kicktv.feature.search.SearchScreen
import com.codeoxy.kicktv.feature.settings.SettingsScreen
import com.codeoxy.kicktv.feature.vod.VodPlayerScreen

@Composable
fun KickNavHost() {
    val navController: NavHostController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    // Both players run full-screen; the rail would steal D-pad focus from
    // the playback controls.
    val isPlayerRoute = currentRoute?.startsWith("live/") == true ||
        currentRoute?.startsWith("vod/") == true ||
        currentRoute?.startsWith("clip/") == true

    // Bumped when the rail's Home is pressed while Home is already showing —
    // HomeScreen treats each bump as a refresh request.
    var homeRefreshTick by remember { mutableIntStateOf(0) }

    // Same idea for Favoriler: re-pressing the tab you are on refreshes it.
    var favoritesRefreshTick by remember { mutableIntStateOf(0) }

    // The rail is drawn over the content rather than beside it, so the content
    // area keeps the same width whether the rail is collapsed or expanded —
    // see NavRailCollapsedWidth.
    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        NavHost(
            navController = navController,
            startDestination = Destination.Home.route,
            modifier = Modifier
                .fillMaxSize()
                .padding(start = if (isPlayerRoute) 0.dp else NavRailCollapsedWidth),
        ) {
            composable(Destination.Home.route) {
                // Everything on Home is live, so a click goes straight into the
                // stream; the profile is reachable from the player's overlay.
                HomeScreen(
                    refreshTick = homeRefreshTick,
                    onChannelClick = { slug ->
                        navController.navigate(Destination.LivePlayer.createRoute(slug))
                    },
                )
            }
            composable(Destination.Categories.route) {
                CategoriesScreen(
                    onCategoryClick = { slug, name ->
                        navController.navigate(Destination.CategoryDetail.createRoute(slug, name))
                    },
                )
            }
            composable(Destination.CategoryDetail.route) { entry ->
                val slug = entry.arguments?.getString("slug").orEmpty()
                // Falls back to the slug if the name is missing — a heading
                // reading "just-chatting" beats no heading at all.
                val name = entry.arguments?.getString("name").orEmpty().ifEmpty { slug }
                CategoryDetailScreen(
                    slug = slug,
                    categoryName = name,
                    onChannelClick = { channelSlug ->
                        navController.navigate(Destination.LivePlayer.createRoute(channelSlug))
                    },
                )
            }
            composable(Destination.Favorites.route) {
                FavoritesScreen(
                    refreshTick = favoritesRefreshTick,
                    // An offline favorite has no stream to open, so it lands on
                    // the profile — where its past broadcasts and clips are.
                    onChannelClick = { slug, isLive ->
                        val route = if (isLive) {
                            Destination.LivePlayer.createRoute(slug)
                        } else {
                            Destination.Profile.createRoute(slug)
                        }
                        navController.navigate(route)
                    },
                    onBrowseLive = {
                        // Same as a rail press: land on Home's root, not on
                        // whatever screen Home was last left on.
                        navController.navigate(Destination.Home.route) {
                            popUpTo(navController.graph.startDestinationId)
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Destination.Search.route) {
                SearchScreen(
                    onChannelClick = { slug ->
                        navController.navigate(Destination.Profile.createRoute(slug))
                    },
                )
            }
            composable(Destination.Settings.route) {
                SettingsScreen(
                    onOpenSync = { navController.navigate(Destination.Sync.route) },
                    onOpenUpdateServer = { navController.navigate(Destination.UpdateServer.route) },
                )
            }
            composable(Destination.Sync.route) {
                SyncScreen()
            }
            composable(Destination.UpdateServer.route) {
                UpdateServerScreen(onDone = { navController.popBackStack() })
            }
            composable(Destination.VodPlayer.route) { entry ->
                val uuid = entry.arguments?.getString("uuid").orEmpty()
                VodPlayerScreen(uuid = uuid)
            }
            composable(Destination.ClipPlayer.route) { entry ->
                val clipId = entry.arguments?.getString("clipId").orEmpty()
                ClipPlayerScreen(clipId = clipId)
            }
            composable(Destination.Profile.route) { entry ->
                val slug = entry.arguments?.getString("slug").orEmpty()
                ProfileScreen(
                    slug = slug,
                    onVideoClick = { uuid ->
                        navController.navigate(Destination.VodPlayer.createRoute(uuid))
                    },
                    onClipClick = { clipId ->
                        navController.navigate(Destination.ClipPlayer.createRoute(clipId))
                    },
                    onWatchLive = {
                        // Coming from this channel's own player? Just go back to it
                        // instead of stacking a second copy.
                        val cameFromPlayer = navController.previousBackStackEntry
                            ?.destination?.route == Destination.LivePlayer.route
                        if (cameFromPlayer) {
                            navController.popBackStack()
                        } else {
                            navController.navigate(Destination.LivePlayer.createRoute(slug))
                        }
                    },
                )
            }
            composable(Destination.LivePlayer.route) { entry ->
                val slug = entry.arguments?.getString("slug").orEmpty()
                LivePlayerScreen(
                    slug = slug,
                    onOpenProfile = {
                        navController.navigate(Destination.Profile.createRoute(slug)) {
                            launchSingleTop = true
                        }
                    },
                )
            }
        }

        if (!isPlayerRoute) {
            NavRail(currentRoute = currentRoute) { destination ->
                if (destination.route == currentRoute) {
                    // Re-selecting the tab you are on doubles as refresh.
                    when (destination) {
                        Destination.Home -> homeRefreshTick++
                        Destination.Favorites -> favoritesRefreshTick++
                        else -> Unit
                    }
                } else {
                    // If the target is already somewhere below us (Home always
                    // is, being the start destination), pop back to it — the
                    // singleTop navigate pattern silently no-ops in that case
                    // and the click appears dead.
                    val poppedBack = navController.popBackStack(destination.route, inclusive = false)
                    if (!poppedBack) {
                        navController.navigate(destination.route) {
                            popUpTo(navController.graph.startDestinationId)
                            launchSingleTop = true
                            // Deliberately not restoreState: a saved stack comes
                            // back at whatever screen the tab was left on, so
                            // Kategoriler would reopen a category's detail
                            // instead of the category list. Pressing a rail item
                            // means "take me to this section", so it lands on the
                            // section's root. Back still walks detail → list
                            // inside the tab.
                        }
                    }
                }
            }
        }
    }
}
