package com.codeoxy.kicktv.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import kotlinx.coroutines.delay

/**
 * What the stream actually offers, read off the player rather than assumed:
 * a channel may be transcoded into five renditions or handed through at
 * source only, and the ceiling is not always 1080p.
 *
 * [maxHeight] null is "let the player choose".
 */
data class QualityOption(val maxHeight: Int?, val label: String)

/**
 * The quality list, opened from the overlay.
 *
 * Picking one sets a ceiling rather than pinning a rendition: everything
 * below stays available, so a stream told "no more than 720p" can still step
 * down when the network asks — 0004 removed a *floor* for exactly that
 * reason and this must not put one back.
 */
@Composable
fun QualityMenu(
    options: List<QualityOption>,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedFocusRequester = remember { FocusRequester() }
    LaunchedEffect(options) {
        runCatching { selectedFocusRequester.requestFocus() }
    }
    BackHandler { onDismiss() }

    // The press that opened this menu is still down; its release would
    // otherwise land on whatever just took focus.
    var acceptsSelect by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SELECT_GRACE_MS)
        acceptsSelect = true
    }

    Column(
        modifier = modifier
            .width(200.dp)
            .background(KickColors.SurfaceElevated, RoundedCornerShape(10.dp))
            .padding(8.dp)
            .onPreviewKeyEvent { event -> !acceptsSelect && event.key in SELECT_KEYS },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "En fazla",
            color = KickColors.TextSecondary,
            fontSize = 11.sp,
            modifier = Modifier.padding(start = 10.dp, top = 4.dp, bottom = 2.dp),
        )
        options.forEach { option ->
            val isSelected = option.maxHeight == selected
            QualityRow(
                label = option.label,
                isSelected = isSelected,
                onClick = { onSelect(option.maxHeight) },
                modifier = if (isSelected) Modifier.focusRequester(selectedFocusRequester) else Modifier,
            )
        }
    }
}

@Composable
private fun QualityRow(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        colors = ClickableSurfaceDefaults.colors(
            containerColor = KickColors.Surface,
            // Focus fills white here too — the one focus language this
            // player speaks, with accent left to mean "this is the one on".
            focusedContainerColor = KickColors.TextPrimary,
            pressedContainerColor = KickColors.TextPrimary,
        ),
        scale = ClickableSurfaceDefaults.scale(
            scale = 1f,
            focusedScale = 1f,
            pressedScale = 1f,
            disabledScale = 1f,
            focusedDisabledScale = 1f,
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(0.dp, KickColors.TextPrimary), shape = RoundedCornerShape(8.dp)),
        ),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        modifier = modifier.fillMaxWidth(),
    ) {
        val isFocused = interactionSource.collectIsFocusedAsState().value
        Text(
            text = if (isSelected) "● $label" else label,
            color = when {
                isFocused -> KickColors.Background
                isSelected -> KickColors.Accent
                else -> KickColors.TextPrimary
            },
            fontSize = 13.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier
                .pointerInput(Unit) { detectTapGestures { onClick() } }
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
        )
    }
}

private val SELECT_KEYS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar)
private const val SELECT_GRACE_MS = 600L
