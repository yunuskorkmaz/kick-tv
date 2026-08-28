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
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.ConfirmDialog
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

// Live status drifts while the screen is open. Re-poll on a timer, but only
// while the screen is actually in front of the user — see the lifecycle gate
// below.
private const val FAVORITES_REFRESH_INTERVAL_MS = 60_000L

@Composable
fun FavoritesScreen(
    onChannelClick: (slug: String, isLive: Boolean) -> Unit,
    onBrowseLive: () -> Unit,
    refreshTick: Int = 0,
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
    val gridState = rememberLazyGridState()

    // Pressing Favoriler while already here re-fetches live status and, unlike
    // the timed background refresh, takes the user back to the top of the list.
    // Compared against the last handled value rather than `> 0`: the tick is a
    // monotonic counter held in the nav host, so a plain `> 0` would re-fire on
    // every fresh entry into the tab and yank focus to the top, overriding the
    // grid's restored position. Initialised to the current tick so a re-entry
    // is a no-op; only an increment while the screen is up counts as a press.
    var handledRefreshTick by remember { mutableIntStateOf(refreshTick) }
    LaunchedEffect(refreshTick) {
        if (refreshTick != handledRefreshTick) {
            handledRefreshTick = refreshTick
            viewModel.refresh()
            runCatching { gridState.scrollToItem(0) }
            gridFocus.focusFirst()
        }
    }

    // Timed background refresh, gated on the lifecycle: repeatOnLifecycle only
    // runs the loop while the screen is RESUMED. It refreshes once the moment
    // the screen comes to the front — arriving on the tab or the app returning
    // from the background — then every interval after, so a favourite that
    // went live catches up on its own. Nothing polls while backgrounded, and
    // navigating away tears this effect down entirely. This refresh never
    // moves focus (see the focus effect below).
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                viewModel.refresh()
                delay(FAVORITES_REFRESH_INTERVAL_MS)
            }
        }
    }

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
                        gridState = gridState,
                        onChannelClick = { slug, isLive -> onChannelClick(slug, isLive) },
                        onRemoveRequest = { pendingRemoval = it },
                    )
                }
            }
        }

        pendingRemoval?.let { status ->
            ConfirmDialog(
                title = status.username,
                message = if (status.isMissing) {
                    "Bu kanal artık bulunamıyor — adı değişmiş ya da hesabı kapanmış olabilir. Favorilerden çıkarılsın mı?"
                } else {
                    "Favorilerden çıkarılsın mı?"
                },
                confirmLabel = "Favorilerden Çıkar",
                onConfirm = {
                    viewModel.removeFavorite(status.slug)
                    pendingRemoval = null
                },
                onDismiss = { pendingRemoval = null },
            )
        }
    }
}

@Composable
private fun FavoritesList(
    favorites: List<FavoriteChannelStatus>,
    gridFocus: GridFocusState,
    gridState: LazyGridState,
    onChannelClick: (slug: String, isLive: Boolean) -> Unit,
    onRemoveRequest: (FavoriteChannelStatus) -> Unit,
) {
    val liveChannels = favorites.filter { it.isLive }
    val offlineChannels = favorites.filter { !it.isLive }

    LazyVerticalGrid(
        columns = GridCells.Fixed(FAVORITES_COLUMNS),
        state = gridState,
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
