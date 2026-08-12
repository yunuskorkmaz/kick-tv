package com.codeoxy.kicktv.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Grid4x4
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import com.codeoxy.kicktv.core.theme.KickColors

private data class RailItem(
    val destination: Destination,
    val icon: ImageVector,
    val contentDescription: String,
)

private val railItems = listOf(
    RailItem(Destination.Home, Icons.Default.Home, "Ana Sayfa"),
    RailItem(Destination.Categories, Icons.Default.Grid4x4, "Kategoriler"),
    RailItem(Destination.Favorites, Icons.Default.Star, "Favoriler"),
    RailItem(Destination.Search, Icons.Default.Search, "Arama"),
    RailItem(Destination.Settings, Icons.Default.Settings, "Ayarlar"),
)

@Composable
fun NavRail(currentRoute: String?, onNavigate: (Destination) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(72.dp)
            .background(KickColors.SurfaceElevated)
            .padding(vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        railItems.forEach { item ->
            val isActive = currentRoute == item.destination.route
            Surface(
                onClick = { onNavigate(item.destination) },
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
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.contentDescription,
                    tint = if (isActive) KickColors.Accent else KickColors.TextSecondary,
                    // tv-material only listens to the D-pad and swallows touch,
                    // so the tap handler lives on the content, which sees the
                    // pointer first — keeps mouse clicks working on emulator.
                    modifier = Modifier
                        .pointerInput(item.destination) {
                            detectTapGestures { onNavigate(item.destination) }
                        }
                        .padding(12.dp)
                        .size(24.dp),
                )
            }
        }
    }
}
