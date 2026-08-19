package com.codeoxy.kicktv.core.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
 * Three dots fading in turn. Only alpha animates, so there is no measure or
 * layout work per frame, and it only runs while something is composed to
 * show it — no spinner ticking away behind a finished screen.
 *
 * Never focusable: waiting is a status, not a control.
 */
@Composable
fun LoadingDots(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "loadingDots")
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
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
                label = "loadingDot$index",
            )
            Box(
                Modifier
                    .alpha(alpha)
                    .size(5.dp)
                    .background(KickColors.Accent, CircleShape),
            )
        }
    }
}

/**
 * Shown while a player is buffering. Without it a stalled stream is a black
 * screen, which reads as the app having frozen rather than the network
 * having stalled. Carries its own dark pill because it sits over video.
 */
@Composable
fun BufferingIndicator(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(Color.Black.copy(alpha = 0.55f), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("Yükleniyor", color = KickColors.TextPrimary, fontSize = 13.sp)
        LoadingDots()
    }
}

private const val DOT_COUNT = 3
private const val DOT_ALPHA_MIN = 0.2f
private const val DOT_CYCLE_MS = 500
private const val DOT_STAGGER_MS = 120
