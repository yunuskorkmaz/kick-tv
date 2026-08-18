package com.codeoxy.kicktv.core.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.codeoxy.kicktv.core.theme.KickColors

/** Ratio that keeps the initial optically centred at any avatar diameter. */
private const val INITIAL_TO_AVATAR_RATIO = 0.45f

/**
 * Circular broadcaster avatar that falls back to the channel's initial.
 *
 * Coil draws nothing at all for a null model, so a listing whose payload has
 * no profile picture left a bare grey disc on the card — which reads as a
 * broken image rather than a missing one. The initial sits underneath the
 * image, so it shows whenever the picture is absent or fails to load, and is
 * covered the moment a real one arrives.
 */
@Composable
fun BroadcasterAvatar(
    avatarUrl: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(KickColors.SurfaceElevated),
        contentAlignment = Alignment.Center,
    ) {
        name.firstOrNull()?.let { initial ->
            Text(
                initial.uppercase(),
                color = KickColors.TextSecondary,
                fontSize = (size.value * INITIAL_TO_AVATAR_RATIO).sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
