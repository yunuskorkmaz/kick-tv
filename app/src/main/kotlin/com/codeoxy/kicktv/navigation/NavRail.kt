package com.codeoxy.kicktv.navigation

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathData
import androidx.compose.ui.input.pointer.pointerInput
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

private val RAIL_WIDTH_COLLAPSED = 72.dp
private val RAIL_WIDTH_EXPANDED = 220.dp

/**
 * Android TV Home-style rail: collapsed to icons-only, expands to show
 * labels while any of its items holds D-pad focus, and collapses again the
 * moment focus moves into the content area. Width change animates via
 * animateContentSize — no scale transform, per the low-RAM constraint.
 */
@Composable
fun NavRail(currentRoute: String?, onNavigate: (Destination) -> Unit) {
    val itemInteractionSources = railItems.associateWith { item ->
        remember(item.destination) { MutableInteractionSource() }
    }
    val isRailFocused = itemInteractionSources.values.any { it.collectIsFocusedAsState().value }

    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(if (isRailFocused) RAIL_WIDTH_EXPANDED else RAIL_WIDTH_COLLAPSED)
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
                        contentDescription = if (isRailFocused) null else item.label,
                        tint = if (isActive) KickColors.Accent else KickColors.TextSecondary,
                        modifier = Modifier.size(24.dp),
                    )
                    if (isRailFocused) {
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
