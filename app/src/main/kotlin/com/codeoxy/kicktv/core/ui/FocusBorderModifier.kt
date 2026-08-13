package com.codeoxy.kicktv.core.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codeoxy.kicktv.core.theme.KickColors

/**
 * Border + glow focus indicator with a 110ms alpha fade. No scale transform,
 * no blur/shader — kept cheap for low-RAM TV boxes.
 *
 * Also makes the element focusable: `clickable` alone does not grant D-pad
 * focusability, so without this the whole screen is unreachable by remote.
 */
@Composable
fun Modifier.focusBorder(
    cornerRadius: Dp = 8.dp,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
): Modifier {
    val isFocused = interactionSource.collectIsFocusedAsState().value
    val focusAlpha by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = tween(durationMillis = 110),
        label = "focusBorderAlpha",
    )
    return this
        .focusable(interactionSource = interactionSource)
        .drawBehind {
            if (focusAlpha > 0f) {
                drawRoundRect(
                    color = KickColors.Accent.copy(alpha = 0.25f * focusAlpha),
                    cornerRadius = CornerRadius(cornerRadius.toPx() + 4f),
                    style = Stroke(width = 8f),
                )
            }
        }
        .border(
            width = 2.dp,
            color = KickColors.Accent.copy(alpha = focusAlpha),
            shape = RoundedCornerShape(cornerRadius),
        )
}
