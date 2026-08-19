package com.codeoxy.kicktv.feature.favorites

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.hilt.navigation.compose.hiltViewModel
import kotlinx.coroutines.delay
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.GridFocusState
import com.codeoxy.kicktv.core.ui.TvTextButton
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.core.ui.rememberGridFocus

/**
 * [onChannelClick] carries the live flag because the destination depends on
 * it: a channel that is broadcasting goes straight into the stream, while an
 * offline one has nothing to play and opens its profile instead.
 */
private const val FAVORITES_COLUMNS = 3

@Composable
fun FavoritesScreen(
    onChannelClick: (slug: String, isLive: Boolean) -> Unit,
    onBrowseLive: () -> Unit,
    viewModel: FavoritesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()

    // Held down on a row: the way out of a favourite without opening its
    // profile, and the only way out for one whose profile no longer opens.
    var pendingRemoval by remember { mutableStateOf<FavoriteChannelStatus?>(null) }

    // Without this the remote lands on the rail with nothing selected in the
    // list, so arrow keys have nowhere to travel and the app feels frozen.
    // Keyed on arrival and on the dialog closing: a background refresh must
    // not drag focus to the top, but a dismissed dialog has to give it back.
    val gridFocus = rememberGridFocus()

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when (val current = state) {
            is UiState.Loading -> {
                Text("Yükleniyor...", color = KickColors.TextSecondary, modifier = Modifier.align(Alignment.Center))
            }
            is UiState.Error -> {
                ErrorState(
                    message = current.message,
                    onRetry = { viewModel.retry() },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            is UiState.Success -> {
                val favorites = current.data
                if (favorites.isEmpty()) {
                    EmptyState(
                        message = "Henüz favori kanalınız yok",
                        actionLabel = "Canlı Yayınlara Göz At",
                        onAction = onBrowseLive,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    LaunchedEffect(favorites.isNotEmpty(), pendingRemoval == null) {
                        if (favorites.isNotEmpty() && pendingRemoval == null) gridFocus.restore()
                    }
                    FavoritesList(
                        favorites = favorites,
                        gridFocus = gridFocus,
                        onChannelClick = { slug, isLive -> onChannelClick(slug, isLive) },
                        onRemoveRequest = { pendingRemoval = it },
                    )
                }
            }
        }

        pendingRemoval?.let { status ->
            RemoveFavoriteDialog(
                status = status,
                onConfirm = {
                    viewModel.removeFavorite(status.slug)
                    pendingRemoval = null
                },
                onDismiss = { pendingRemoval = null },
            )
        }
    }
}

/**
 * Asks before dropping a favourite. Reachable by holding the remote's select
 * button on any row — and by a plain press on a channel that no longer
 * exists, since there is nowhere else for that press to go.
 */
@Composable
private fun RemoveFavoriteDialog(
    status: FavoriteChannelStatus,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cancelFocusRequester = remember { FocusRequester() }
    LaunchedEffect(status.slug) {
        runCatching { cancelFocusRequester.requestFocus() }
    }
    BackHandler { onDismiss() }

    // Two things keep the press that opened this dialog from answering it.
    //
    // The button that takes focus is Vazgeç, not the one that deletes: the
    // release of a long press lands on whatever is focused, and landing on
    // "cancel" costs a second attempt while landing on "remove" costs the
    // favourite. And for a moment after the dialog appears, select presses
    // are ignored outright, so the usual case is not even a flicker.
    var acceptsSelect by remember(status.slug) { mutableStateOf(false) }
    LaunchedEffect(status.slug) {
        delay(SELECT_GRACE_MS)
        acceptsSelect = true
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.8f))
            .onPreviewKeyEvent { event ->
                // Arrows keep working throughout; only select is held back.
                !acceptsSelect && event.key in SELECT_KEYS
            },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .background(KickColors.SurfaceElevated, RoundedCornerShape(12.dp))
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                status.username,
                color = KickColors.TextPrimary,
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                if (status.isMissing) {
                    "Bu kanal artık bulunamıyor — adı değişmiş ya da hesabı kapanmış olabilir. Favorilerden çıkarılsın mı?"
                } else {
                    "Favorilerden çıkarılsın mı?"
                },
                color = KickColors.TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TvTextButton(
                    text = "Vazgeç",
                    onClick = onDismiss,
                    modifier = Modifier.focusRequester(cancelFocusRequester),
                )
                TvTextButton(text = "Favorilerden Çıkar", onClick = onConfirm)
            }
        }
    }
}

@Composable
private fun FavoritesList(
    favorites: List<FavoriteChannelStatus>,
    gridFocus: GridFocusState,
    onChannelClick: (slug: String, isLive: Boolean) -> Unit,
    onRemoveRequest: (FavoriteChannelStatus) -> Unit,
) {
    val liveChannels = favorites.filter { it.isLive }
    val offlineChannels = favorites.filter { !it.isLive }

    LazyVerticalGrid(
        columns = GridCells.Fixed(FAVORITES_COLUMNS),
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (liveChannels.isNotEmpty()) {
            // Headers span the row so the live/offline grouping still reads as
            // two sections rather than two cells in a grid of channels.
            item(key = "header_live", span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("Canlı")
            }
            itemsIndexed(liveChannels, key = { _, status -> status.slug }) { index, status ->
                FavoriteChannelRow(
                    status = status,
                    onClick = {
                        if (status.isMissing) onRemoveRequest(status)
                        else onChannelClick(status.slug, status.isLive)
                    },
                    onLongClick = { onRemoveRequest(status) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(gridFocus.itemModifier(index, favorites.size)),
                )
            }
        }
        if (offlineChannels.isNotEmpty()) {
            item(key = "header_offline", span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader("Çevrimdışı")
            }
            itemsIndexed(offlineChannels, key = { _, status -> status.slug }) { index, status ->
                FavoriteChannelRow(
                    status = status,
                    onClick = {
                        if (status.isMissing) onRemoveRequest(status)
                        else onChannelClick(status.slug, status.isLive)
                    },
                    onLongClick = { onRemoveRequest(status) },
                    modifier = Modifier
                        .fillMaxWidth()
                        // Offline rows continue the live ones' numbering, so
                        // the remembered index means the same thing in both.
                        .then(gridFocus.itemModifier(liveChannels.size + index, favorites.size)),
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        color = KickColors.TextSecondary,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
    )
}

private val SELECT_KEYS = setOf(Key.DirectionCenter, Key.Enter, Key.NumPadEnter, Key.Spacebar)

// Long enough to outlast the release of the press that opened the dialog,
// short enough that a deliberate answer never waits on it.
private const val SELECT_GRACE_MS = 600L
