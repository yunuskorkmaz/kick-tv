package com.codeoxy.kicktv.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.focusBorder

private data class RailItem(val destination: Destination, val label: String)

private val railItems = listOf(
    RailItem(Destination.Home, "⌂"),
    RailItem(Destination.Categories, "▦"),
    RailItem(Destination.Favorites, "★"),
    RailItem(Destination.Search, "⌕"),
    RailItem(Destination.Settings, "⚙"),
)

@Composable
fun NavRail(currentRoute: String?, onNavigate: (Destination) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .width(64.dp)
            .background(KickColors.SurfaceElevated),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        railItems.forEach { item ->
            val isActive = currentRoute == item.destination.route
            val interactionSource = remember { MutableInteractionSource() }
            Text(
                text = item.label,
                color = if (isActive) KickColors.Accent else KickColors.TextSecondary,
                modifier = Modifier
                    .padding(vertical = 8.dp)
                    .focusBorder(cornerRadius = 8.dp, interactionSource = interactionSource)
                    .background(
                        if (isActive) KickColors.Surface else Color.Transparent,
                        RoundedCornerShape(8.dp),
                    )
                    .padding(10.dp)
                    .clickable(interactionSource = interactionSource, indication = null) {
                        onNavigate(item.destination)
                    },
            )
        }
    }
}
