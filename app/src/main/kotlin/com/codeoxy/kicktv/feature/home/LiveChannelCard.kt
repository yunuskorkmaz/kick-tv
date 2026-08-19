package com.codeoxy.kicktv.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.BroadcasterAvatar
import com.codeoxy.kicktv.data.channels.LiveChannel

/**
 * Column count for any grid of [LiveChannelCard]s, derived from the width the
 * grid actually gets rather than pinned to a number.
 *
 * Five fixed columns left each card near 170dp wide on a 960dp-wide 1080p TV:
 * the title and channel name were unreadable from sofa distance, and the same
 * five columns wasted a wider panel. A minimum width gives four roomy columns
 * on a standard TV and adds more only where there is genuinely space.
 */
val LiveChannelGridCells: GridCells = GridCells.Adaptive(minSize = 200.dp)

@Composable
fun LiveChannelCard(
    channel: LiveChannel,
    onClick: () -> Unit,
    // Held down on the remote: favourite or unfavourite without leaving the
    // grid. Adding one otherwise means opening the stream, summoning the
    // overlay and going through the profile.
    onLongClick: () -> Unit,
    isFavorite: Boolean,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused = interactionSource.collectIsFocusedAsState().value
    Surface(
        onClick = onClick,
        onLongClick = onLongClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = KickColors.Surface,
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
                shape = RoundedCornerShape(8.dp),
            ),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        modifier = modifier.drawBehind {
            if (isFocused) {
                drawRoundRect(
                    color = KickColors.Accent.copy(alpha = 0.25f),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                    style = Stroke(width = 8f),
                )
            }
        },
    ) {
      // tv-material swallows touch, so the tap handler sits on the content,
      // which sees the pointer first — keeps mouse clicks working on emulator.
      Column(
          Modifier.pointerInput(Unit) {
              detectTapGestures(
                  onTap = { onClick() },
                  onLongPress = { onLongClick() },
              )
          },
      ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            AsyncImage(
                model = channel.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
            )
            // Bottom-up gradient so the viewer badge stays legible over bright thumbnails.
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                            startY = 0.5f,
                        ),
                    ),
            )
            Row(
                Modifier.fillMaxWidth().padding(5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Badge(text = "CANLI", background = KickColors.Accent, textColor = KickColors.AccentText)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (isFavorite) {
                        Badge(text = "★", background = KickColors.Accent, textColor = KickColors.AccentText)
                    }
                    // A size up on the count alone: it is the number people
                    // actually read off a wall of thumbnails, and at 9sp from
                    // sofa distance it was the smallest thing on the card.
                    Badge(
                        text = "● ${channel.viewerCount}",
                        background = Color.Black.copy(alpha = 0.65f),
                        textColor = KickColors.TextPrimary,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Avatar and channel name share a line; the title gets its own,
            // full card width. Hanging the title off the avatar's right edge
            // wasted the width under the avatar and left it wrapping early.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BroadcasterAvatar(
                    avatarUrl = channel.broadcasterAvatarUrl,
                    name = channel.broadcasterName,
                    size = 32.dp,
                )
                Text(
                    channel.broadcasterName,
                    color = KickColors.TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Two lines so every card in a row stays the same height; 14sp so
            // the title doesn't crowd out the thumbnail on a 200dp-wide card.
            Text(
                channel.title,
                color = KickColors.TextPrimary,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp,
                ),
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            channel.categoryName?.let {
                Text(
                    it,
                    color = KickColors.Accent,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
      }
    }
}

@Composable
private fun Badge(
    text: String,
    background: Color,
    textColor: Color,
    fontSize: androidx.compose.ui.unit.TextUnit = 9.sp,
) {
    Box(
        Modifier
            .background(background, RoundedCornerShape(3.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text, color = textColor, fontSize = fontSize)
    }
}
