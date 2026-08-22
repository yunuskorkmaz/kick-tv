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
import androidx.compose.foundation.layout.fillMaxSize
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

/**
 * Crockford's base32 — the pairing code alphabet, in four rows of eight. No
 * I, L, O or U, so nothing on screen can be read back as something else.
 */
val PAIRING_CODE_ROWS = listOf(
    "01234567".toList(),
    "89ABCDEF".toList(),
    "GHJKMNPQ".toList(),
    "RSTVWXYZ".toList(),
)

/**
 * The same keyboard, for typing a server address instead of a channel name.
 * Lower case because host names are, and with the four characters a URL
 * cannot do without — anything more would be a keyboard nobody can cross in
 * a reasonable number of D-pad presses.
 */
val URL_ROWS = listOf(
    "abcdefg".toList(),
    "hijklmn".toList(),
    "opqrstu".toList(),
    "vwxyz-_".toList(),
    "0123456".toList(),
    "789.:/".toList(),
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
    rows: List<List<Char>> = ROWS,
    confirmLabel: String = "Ara",
    showSpace: Boolean = true,
    /**
     * Whether the confirm key would do anything if pressed. A key that is
     * accent-filled but inert is worse than one that plainly is not ready.
     */
    confirmEnabled: Boolean = true,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        rows.forEachIndexed { rowIndex, row ->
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
        // The bottom row spans exactly as many columns as the widest letter
        // row. Anything narrower leaves the letters above the gap with
        // nothing underneath them, and pressing down there does nothing at
        // all — the remote appears to have stopped working.
        val columns = rows.maxOf { it.size }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val spaceWidth = if (showSpace) 3 else 0
            val backspaceWidth = (columns - spaceWidth) / 2
            if (showSpace) {
                KeyboardKey(label = "Boşluk", onClick = onSpacePress, widthMultiplier = spaceWidth)
            }
            KeyboardKey(label = "Sil", onClick = onBackspacePress, widthMultiplier = backspaceWidth)
            KeyboardKey(
                label = confirmLabel,
                onClick = { if (confirmEnabled) onConfirmPress() },
                widthMultiplier = columns - spaceWidth - backspaceWidth,
                accent = confirmEnabled,
            )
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
        // An accent border on an accent fill is invisible, so the confirm
        // key gets the contrasting treatment instead — the same rule the
        // shared focusBorder follows for anything already filled with accent.
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                border = BorderStroke(
                    if (accent) 3.dp else 2.dp,
                    if (accent) KickColors.TextPrimary else KickColors.Accent,
                ),
                shape = RoundedCornerShape(6.dp),
            ),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(6.dp)),
        modifier = modifier
            .size(width = keyWidth, height = KEY_SIZE)
            .drawBehind {
                if (isFocused) {
                    drawRoundRect(
                        // On accent the glow would be lost too; the dark
                        // ground reads as a gap punched around the key.
                        color = (if (accent) KickColors.Background else KickColors.Accent)
                            .copy(alpha = 0.25f),
                        cornerRadius = CornerRadius(10.dp.toPx()),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            },
    ) {
        Box(
            modifier = Modifier
                // Centering needs room to centre in: without this the Box
                // shrinks to the label and settles wherever the Surface puts
                // a child that does not fill it, which is the top-left
                // corner. Every key was reading slightly off.
                .fillMaxSize()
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
