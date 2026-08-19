package com.codeoxy.kicktv.feature.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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

/** Thumbnail + title card used by both the Clips and Videos (VOD) tabs. */
@Composable
fun ProfileMediaCard(
    title: String,
    thumbnailUrl: String?,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * How far through this recording the viewer got, 0..1, or null for one
     * they have not started. Drawn as a line across the bottom of the
     * thumbnail — the same shorthand every video app uses, and the only
     * place the resumed position is visible at all.
     */
    watchedFraction: Float? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused = interactionSource.collectIsFocusedAsState().value
    Surface(
        onClick = onClick,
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
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        },
    ) {
        // tv-material swallows touch, so the tap handler sits on the content,
        // which sees the pointer first — keeps mouse clicks working on emulator.
        Column(Modifier.pointerInput(Unit) { detectTapGestures { onClick() } }) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
                AsyncImage(
                    model = thumbnailUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(KickColors.SurfaceElevated),
                )
                Text(
                    subtitle,
                    color = KickColors.TextPrimary,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .background(Color.Black.copy(alpha = 0.65f), RoundedCornerShape(3.dp))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                )
                if (watchedFraction != null) {
                    Box(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(WATCHED_LINE_HEIGHT)
                            // The track is what says "you started this" when
                            // the progress itself is a sliver: a five-hour
                            // broadcast watched for twenty-five minutes is
                            // eight percent of the card, and a dark track on
                            // a dark thumbnail showed nothing at all.
                            .background(KickColors.TextSecondary.copy(alpha = 0.55f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxHeight()
                                // Floored so "started" is always legible.
                                // Broadcasts run for hours: twenty-five
                                // minutes into a five-hour stream is eight
                                // percent, and a minute in is half of one —
                                // truthful widths that show the viewer
                                // nothing. Below the floor the bar says
                                // "you have been here", which is the part
                                // that matters.
                                .fillMaxWidth(
                                    watchedFraction.coerceIn(MIN_VISIBLE_WATCHED_FRACTION, 1f),
                                )
                                .background(KickColors.Accent),
                        )
                    }
                }
            }
            Text(
                title,
                color = KickColors.TextPrimary,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(8.dp),
            )
        }
    }
}

// Thin enough to read as a mark on the picture rather than part of the card.
private val WATCHED_LINE_HEIGHT = 5.dp

private const val MIN_VISIBLE_WATCHED_FRACTION = 0.04f
