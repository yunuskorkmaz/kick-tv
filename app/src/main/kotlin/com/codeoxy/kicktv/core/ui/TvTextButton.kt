package com.codeoxy.kicktv.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors

/**
 * The one way this app renders a focusable text action. tv-material Surface
 * owns D-pad focus and select-press correctly; plain `clickable` text does
 * not reliably receive DPAD_CENTER clicks. Scale stays pinned to 1f per the
 * low-RAM no-scale-animation constraint.
 */
@Composable
fun TvTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = KickColors.Surface,
            focusedContainerColor = KickColors.Surface,
            pressedContainerColor = KickColors.SurfaceElevated,
        ),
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
        modifier = modifier,
    ) {
        Text(
            text = text,
            color = KickColors.TextPrimary,
            fontSize = 14.sp,
            // tv-material swallows touch, so the tap handler sits on the
            // content, which sees the pointer first — keeps mouse clicks
            // working on emulator.
            modifier = Modifier
                .pointerInput(Unit) {
                    detectTapGestures { onClick() }
                }
                .padding(horizontal = 18.dp, vertical = 9.dp),
        )
    }
}
