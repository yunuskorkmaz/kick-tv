package com.codeoxy.kicktv.feature.sync

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.data.sync.PAIRING_CODE_LENGTH

/**
 * The code as it is being typed: eight boxes, filled left to right.
 *
 * Nothing here is focusable. The keyboard below owns the remote, exactly as
 * on the search screen — an earlier version made each box a wheel the D-pad
 * turned, which meant eight characters cost dozens of presses and, because
 * the boxes answered up and down themselves, the confirm button could not be
 * reached at all.
 *
 * The box waiting for the next character carries an accent bar underneath.
 * That is a caret, not a focus ring: focus is somewhere else entirely, and
 * there is nothing in this row it could be confused with.
 */
@Composable
fun PairingCodeDisplay(code: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(PAIRING_CODE_LENGTH) { index ->
            CodeBox(
                character = code.getOrNull(index),
                isNext = index == code.length,
            )
            // The separator people read the code back with.
            if (index == 3) {
                Text("–", color = KickColors.TextSecondary, fontSize = 26.sp)
            }
        }
    }
}

@Composable
private fun CodeBox(character: Char?, isNext: Boolean) {
    Box(
        modifier = Modifier.size(width = 46.dp, height = 60.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 46.dp, height = 60.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(KickColors.SurfaceElevated),
        )
        Text(
            character?.toString() ?: "",
            color = KickColors.TextPrimary,
            fontSize = 26.sp,
            fontWeight = FontWeight.SemiBold,
            // Monospaced so the row does not shift as characters land.
            fontFamily = FontFamily.Monospace,
        )
        if (isNext) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(KickColors.Accent),
            )
        }
    }
}
