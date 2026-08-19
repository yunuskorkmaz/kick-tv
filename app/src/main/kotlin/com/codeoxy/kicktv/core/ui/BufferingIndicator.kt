package com.codeoxy.kicktv.core.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors

/**
 * Shown while a player is buffering. Without it a stalled stream is a black
 * screen, which reads as the app having frozen rather than the network
 * having stalled.
 *
 * Three dots fading in turn: only alpha animates, so there is no layout or
 * measure work per frame, and it runs only while buffering.
 *
 * Not focusable — it is a status, not a control, and a stop on the way
 * between the video and the overlay's buttons would be a nuisance.
 */
@Composable
fun BufferingIndicator(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "buffering")
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text("Yükleniyor", color = KickColors.TextPrimary, fontSize = 13.sp)
        repeat(DOT_COUNT) { index ->
            val alpha by transition.animateFloat(
                initialValue = DOT_ALPHA_MIN,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = DOT_CYCLE_MS,
                        delayMillis = index * DOT_STAGGER_MS,
                    ),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "bufferingDot$index",
            )
            androidx.compose.foundation.layout.Box(
                Modifier
                    .alpha(alpha)
                    .size(5.dp)
                    .background(KickColors.Accent, CircleShape),
            )
        }
    }
}

private const val DOT_COUNT = 3
private const val DOT_ALPHA_MIN = 0.2f
private const val DOT_CYCLE_MS = 500
private const val DOT_STAGGER_MS = 120
