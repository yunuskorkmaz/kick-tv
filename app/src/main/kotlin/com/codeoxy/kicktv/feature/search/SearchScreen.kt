package com.codeoxy.kicktv.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.UiState

// 13 keys per row at KEY_SIZE with KEY_GAP between them. A 1080p TV is only
// 960dp wide at its usual 320dpi, so the keyboard has to stay near a third of
// that or the results pane is squeezed down to ellipsised names.
private val KEYBOARD_WIDTH = KEY_SIZE * KEYS_PER_ROW + KEY_GAP * (KEYS_PER_ROW - 1)

@Composable
fun SearchScreen(
    onChannelClick: (String) -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val query by viewModel.query.collectAsState()
    val state by viewModel.state.collectAsState()

    // Without this the screen composes with nothing focused and the remote is
    // dead — no key ever receives DPAD_CENTER, so no search can be run.
    val firstKeyFocusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        runCatching { firstKeyFocusRequester.requestFocus() }
    }

    // Leaving the tab clears the search. The rail navigates with
    // saveState/restoreState, so the ViewModel survives and would otherwise
    // hand back the previous query on return. Navigating to a channel does
    // not dispose this screen, so that flow keeps its results.
    DisposableEffect(Unit) {
        onDispose { viewModel.reset() }
    }

    Row(Modifier.fillMaxSize().background(KickColors.Background).padding(16.dp)) {
        Column(
            // Fixed width: QueryField fills its parent, so an unbounded Column
            // stretches across the whole Row and leaves the results pane no
            // space to draw in. The keyboard is 13 keys wide at 36dp + 6dp gaps.
            modifier = Modifier.fillMaxHeight().width(KEYBOARD_WIDTH),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            QueryField(query = query)
            OnScreenKeyboard(
                onCharPress = viewModel::appendChar,
                onSpacePress = viewModel::appendSpace,
                onBackspacePress = viewModel::backspace,
                onConfirmPress = viewModel::submit,
                firstKeyFocusRequester = firstKeyFocusRequester,
            )
        }
        Box(
            // weight(1f) so the results take every pixel the keyboard column
            // leaves, instead of sharing the row evenly with the empty space
            // under the keyboard.
            modifier = Modifier.weight(1f).fillMaxHeight().padding(start = 24.dp),
        ) {
            when (val current = state) {
                null -> EmptyState(
                    "Aramak için klavyeyi kullanın",
                    modifier = Modifier.align(Alignment.Center),
                )
                is UiState.Loading -> {
                    Text("Aranıyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
                }
                is UiState.Error -> {
                    ErrorState(
                        message = current.message,
                        onRetry = viewModel::submit,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }
                is UiState.Success -> {
                    if (current.data.isEmpty()) {
                        EmptyState(
                            "\"$query\" için sonuç bulunamadı",
                            modifier = Modifier.align(Alignment.Center),
                        )
                    } else {
                        // Grid rather than a single column, per the design spec —
                        // a full-width row per result wastes most of a TV screen.
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(current.data, key = { it.slug }) { result ->
                                SearchResultRow(
                                    result = result,
                                    onClick = { onChannelClick(result.slug) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueryField(query: String) {
    Text(
        text = query.ifEmpty { "Kanal ara..." },
        color = if (query.isEmpty()) KickColors.TextSecondary else KickColors.TextPrimary,
        style = MaterialTheme.typography.titleMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .fillMaxWidth()
            .background(KickColors.Surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}
