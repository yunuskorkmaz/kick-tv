package com.codeoxy.kicktv.feature.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors

// Seven per row rather than thirteen: a 1080p TV is only 960dp wide at its
// usual 320dpi, and a 13-wide keyboard eats a third of that, leaving the
// results grid too narrow to show a full channel name.
private val ROWS = listOf(
    "ABCDEFG".toList(),
    "HIJKLMN".toList(),
    "OPQRSTU".toList(),
    "VWXYZ".toList(),
)

// Shared with SearchScreen, which sizes the keyboard column from these.
internal const val KEYS_PER_ROW = 7
internal val KEY_SIZE = 34.dp
internal val KEY_GAP = 6.dp

/**
 * D-pad on-screen keyboard: A-Z rows plus a bottom row for space / backspace
 * / confirm. Each key is a tv-material Surface so it's D-pad focusable —
 * plain Text/clickable does not reliably receive DPAD_CENTER.
 */
@Composable
fun OnScreenKeyboard(
    onCharPress: (Char) -> Unit,
    onSpacePress: () -> Unit,
    onBackspacePress: () -> Unit,
    onConfirmPress: () -> Unit,
    modifier: Modifier = Modifier,
    firstKeyFocusRequester: FocusRequester? = null,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ROWS.forEachIndexed { rowIndex, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                row.forEachIndexed { charIndex, char ->
                    val isFirstKey = rowIndex == 0 && charIndex == 0
                    KeyboardKey(
                        label = char.toString(),
                        onClick = { onCharPress(char) },
                        modifier = if (isFirstKey && firstKeyFocusRequester != null) {
                            Modifier.focusRequester(firstKeyFocusRequester)
                        } else {
                            Modifier
                        },
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            KeyboardKey(label = "Boşluk", onClick = onSpacePress, widthMultiplier = 3)
            KeyboardKey(label = "Sil", onClick = onBackspacePress, widthMultiplier = 2)
            KeyboardKey(label = "Ara", onClick = onConfirmPress, widthMultiplier = 2, accent = true)
        }
    }
}

@Composable
private fun KeyboardKey(
    label: String,
    onClick: () -> Unit,
    widthMultiplier: Int = 1,
    accent: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused = interactionSource.collectIsFocusedAsState().value
    val keyWidth = KEY_SIZE * widthMultiplier + KEY_GAP * (widthMultiplier - 1)

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (accent) KickColors.Accent else KickColors.Surface,
            focusedContainerColor = if (accent) KickColors.Accent else KickColors.Surface,
            pressedContainerColor = if (accent) KickColors.Accent else KickColors.SurfaceElevated,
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
                shape = RoundedCornerShape(6.dp),
            ),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        modifier = modifier
            .size(width = keyWidth, height = KEY_SIZE)
            .drawBehind {
                if (isFocused) {
                    drawRoundRect(
                        color = KickColors.Accent.copy(alpha = 0.25f),
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            },
    ) {
        Box(
            modifier = Modifier
                // tv-material swallows touch, so the tap handler sits on the
                // content, which sees the pointer first — keeps mouse clicks
                // working on emulator.
                .pointerInput(Unit) { detectTapGestures { onClick() } }
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                label,
                color = if (accent) KickColors.AccentText else KickColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
