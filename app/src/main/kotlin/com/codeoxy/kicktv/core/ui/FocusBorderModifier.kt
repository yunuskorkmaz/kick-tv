package com.codeoxy.kicktv.core.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.codeoxy.kicktv.core.theme.KickColors

/**
 * Border + glow focus indicator. No scale transform — kept cheap for low-RAM TV boxes.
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
    return this
        .focusable(interactionSource = interactionSource)
        .drawBehind {
            if (isFocused) {
                drawRoundRect(
                    color = KickColors.Accent.copy(alpha = 0.25f),
                    cornerRadius = CornerRadius(cornerRadius.toPx() + 4f),
                    style = Stroke(width = 8f),
                )
            }
        }
        .border(
            width = 2.dp,
            color = if (isFocused) KickColors.Accent else Color.Transparent,
            shape = RoundedCornerShape(cornerRadius),
        )
}
