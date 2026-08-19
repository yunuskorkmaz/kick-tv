package com.codeoxy.kicktv.navigation

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors

private data class RailItem(
    val destination: Destination,
    val icon: ImageVector,
    val label: String,
)

/**
 * Four squares in a 24dp viewport. Declared here rather than pulled from
 * material-icons-extended: that artifact ships thousands of vectors to give
 * us this one, and the DEX it adds is paid for on every class load.
 */
private val CategoriesGridIcon: ImageVector = ImageVector.Builder(
    name = "CategoriesGrid",
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = 24f,
    viewportHeight = 24f,
).apply {
    listOf(3f to 3f, 13f to 3f, 3f to 13f, 13f to 13f).forEach { (left, top) ->
        addPath(
            pathData = PathData {
                moveTo(left, top)
                horizontalLineToRelative(8f)
                verticalLineToRelative(8f)
                horizontalLineToRelative(-8f)
                close()
            },
            // Overridden by Icon's tint; only the shape matters here.
            fill = SolidColor(Color.Black),
        )
    }
}.build()

private val railItems = listOf(
    RailItem(Destination.Home, Icons.Default.Home, "Ana Sayfa"),
    RailItem(Destination.Categories, CategoriesGridIcon, "Kategoriler"),
    RailItem(Destination.Favorites, Icons.Default.Star, "Favoriler"),
    RailItem(Destination.Search, Icons.Default.Search, "Arama"),
    RailItem(Destination.Settings, Icons.Default.Settings, "Ayarlar"),
)

/**
 * The width the rail always occupies in the layout. The expanded rail draws
 * over the content instead of pushing it: content that resizes when the rail
 * gains focus re-measures every visible card, and with width-derived columns
 * it also drops a column and re-requests every thumbnail at the new size.
 */
val NavRailCollapsedWidth = 72.dp

private val RAIL_WIDTH_EXPANDED = 220.dp

// Long enough to cover the frame or two where focus is in flight between two
// rail items, short enough that leaving the rail still feels immediate.
private const val FOCUS_HANDOVER_GRACE_MS = 120L

// Covers the frame or two where focus is in flight between two rail items.
private const val FOCUS_ARRIVAL_GRACE_MS = 180L

// A screen change is the one moment focus arrives here without anyone asking
// for it: the outgoing screen is gone and the incoming one has nothing
// focusable yet. Waiting it out with a longer arrival grace was a race
// against how fast the box composes a grid — it held on an emulator and lost
// on a television. The route change itself is the signal, so it is used
// directly. Long enough for the slowest screen to claim its focus back.
private const val ROUTE_SETTLE_MS = 1_200L

/**
 * Android TV Home-style rail: collapsed to icons-only, expands to show
 * labels while any of its items holds D-pad focus, and collapses again the
 * moment focus moves into the content area. Width change animates via
 * animateContentSize — no scale transform, per the low-RAM constraint.
 *
 * Drawn over the content, not beside it: see [NavRailCollapsedWidth].
 */
@Composable
fun NavRail(currentRoute: String?, onNavigate: (Destination) -> Unit) {
    val itemInteractionSources = railItems.associateWith { item ->
        remember(item.destination) { MutableInteractionSource() }
    }

    // Whether focus is anywhere inside the rail, read from the container
    // rather than from the items. Per-item focus flickers off for a frame
    // while focus travels between two items, and drops to the rail entirely
    // while a screen transition tears the old content down — either one
    // would make the rail expand or collapse on its own.
    var railHasFocus by remember { mutableStateOf(false) }
    var isRailExpanded by remember { mutableStateOf(false) }

    // True while a screen change is settling. Note this only *withholds*
    // expansion — it never collapses a rail that is already open, so pressing
    // a rail item (which changes the route while focus stays here) does not
    // make it shut and reopen.
    var routeSettling by remember { mutableStateOf(true) }
    LaunchedEffect(currentRoute) {
        routeSettling = true
        delay(ROUTE_SETTLE_MS)
        routeSettling = false
    }

    // A frame either way is a handover, not a decision: only focus that
    // arrives and stays means the user came here, and only a gap that
    // outlasts the grace means they left.
    LaunchedEffect(railHasFocus, routeSettling) {
        if (railHasFocus) {
            if (routeSettling) return@LaunchedEffect
            delay(FOCUS_ARRIVAL_GRACE_MS)
            isRailExpanded = true
        } else {
            delay(FOCUS_HANDOVER_GRACE_MS)
            isRailExpanded = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .onFocusChanged { railHasFocus = it.hasFocus }
            .width(if (isRailExpanded) RAIL_WIDTH_EXPANDED else NavRailCollapsedWidth)
            .animateContentSize(animationSpec = tween(durationMillis = 150))
            .background(KickColors.SurfaceElevated)
            .padding(vertical = 20.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        railItems.forEach { item ->
            val isActive = currentRoute == item.destination.route
            val interactionSource = itemInteractionSources.getValue(item)

            Surface(
                onClick = { onNavigate(item.destination) },
                interactionSource = interactionSource,
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = if (isActive) KickColors.Surface else Color.Transparent,
                    focusedContainerColor = KickColors.Surface,
                    pressedContainerColor = KickColors.Surface,
                ),
                // No scale on focus — border + glow only, per the low-RAM performance constraint.
                scale = ClickableSurfaceDefaults.scale(
                    scale = 1f,
                    focusedScale = 1f,
                    pressedScale = 1f,
                    disabledScale = 1f,
                    focusedDisabledScale = 1f,
                ),
                border = ClickableSurfaceDefaults.border(
                    focusedBorder = Border(
                        border = BorderStroke(2.dp, KickColors.Accent),
                        shape = RoundedCornerShape(10.dp),
                    ),
                ),
                shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(10.dp)),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        // tv-material only listens to the D-pad and swallows touch,
                        // so the tap handler lives on the content, which sees the
                        // pointer first — keeps mouse clicks working on emulator.
                        .pointerInput(item.destination) {
                            detectTapGestures { onNavigate(item.destination) }
                        }
                        .padding(12.dp),
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = if (isRailExpanded) null else item.label,
                        tint = if (isActive) KickColors.Accent else KickColors.TextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                    if (isRailExpanded) {
                        Text(
                            text = item.label,
                            color = if (isActive) KickColors.Accent else KickColors.TextPrimary,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        }
    }
}
