package com.codeoxy.kicktv.core.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import kotlinx.coroutines.delay

/**
 * Asks before doing something the viewer would rather not do by accident.
 *
 * Two things keep the press that opened it from answering it. Cancel takes
 * the focus, so a release landing on a button costs a second attempt rather
 * than the thing being confirmed; and select presses are ignored for a
 * moment after it appears, which is what a held button's release runs into.
 * Both matter because the usual way here is holding select on a card.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cancelFocusRequester = remember { FocusRequester() }
    LaunchedEffect(title, message) {
        runCatching { cancelFocusRequester.requestFocus() }
    }
    BackHandler { onDismiss() }

    var acceptsSelect by remember(title, message) { mutableStateOf(false) }
    LaunchedEffect(title, message) {
        delay(SELECT_GRACE_MS)
        acceptsSelect = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f))
            // Arrows keep working throughout; only select is held back.
            .onPreviewKeyEvent { event -> !acceptsSelect && event.key in SELECT_KEYS },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .background(KickColors.SurfaceElevated, RoundedCornerShape(12.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, color = KickColors.TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(message, color = KickColors.TextSecondary, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvTextButton(
                    text = "Vazgeç",
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(cancelFocusRequester),
                )
                TvTextButton(text = confirmLabel, onClick = onConfirm)
            }
        }
    }
}

private val SELECT_KEYS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar)

// Long enough to outlast the release of the press that opened the dialog,
// short enough that a deliberate answer never waits on it.
private const val SELECT_GRACE_MS = 600L
