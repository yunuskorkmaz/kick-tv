package com.codeoxy.kicktv.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors

/**
 * Network error state: short message + retry button. The retry button grabs
 * focus on appearance — otherwise the remote has nothing to land on and the
 * error screen is a dead end for D-pad users.
 */
@Composable
fun ErrorState(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val retryFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { retryFocusRequester.requestFocus() }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message, color = KickColors.TextSecondary)
        TvTextButton(
            text = "Yeniden Dene",
            onClick = onRetry,
            modifier = Modifier.focusRequester(retryFocusRequester),
        )
    }
}

@Composable
fun EmptyState(message: String, modifier: Modifier = Modifier) {
    Text(message, color = KickColors.TextSecondary, modifier = modifier)
}

/**
 * Empty state with a way out — e.g. Favorites with nothing in it yet. The
 * action button grabs focus on appearance, same reasoning as [ErrorState].
 */
@Composable
fun EmptyState(
    message: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val actionFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { actionFocusRequester.requestFocus() }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message, color = KickColors.TextSecondary)
        TvTextButton(
            text = actionLabel,
            onClick = onAction,
            modifier = Modifier.focusRequester(actionFocusRequester),
        )
    }
}
