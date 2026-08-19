package com.codeoxy.kicktv.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
 * First-load state for a screen that has nothing to show yet. Without it a
 * grid composes empty and the content appears out of nowhere a second later,
 * which reads as the app having done nothing at all.
 */
@Composable
fun LoadingState(message: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(message, color = KickColors.TextSecondary)
        LoadingDots()
    }
}

/**
 * The tail of a paging grid while the next page is on its way, and the way
 * back when it fails.
 *
 * Deliberately does not grab focus the way [ErrorState] does: the user is
 * somewhere in the grid when this appears, and pulling them to the bottom of
 * the list would be worse than the failure it is reporting.
 */
@Composable
fun AppendLoadingRow(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth().padding(vertical = 20.dp), contentAlignment = Alignment.Center) {
        LoadingDots()
    }
}

@Composable
fun AppendErrorRow(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Daha fazlası yüklenemedi", color = KickColors.TextSecondary)
        TvTextButton(text = "Yeniden Dene", onClick = onRetry)
    }
}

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
