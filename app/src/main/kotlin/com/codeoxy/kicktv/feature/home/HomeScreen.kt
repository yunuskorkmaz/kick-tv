package com.codeoxy.kicktv.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.core.ui.ConfirmDialog
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.AppendErrorRow
import com.codeoxy.kicktv.core.ui.AppendLoadingRow
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.LoadingPill
import com.codeoxy.kicktv.core.ui.LoadingState
import com.codeoxy.kicktv.core.ui.rememberGridFocus

@Composable
fun HomeScreen(
    onChannelClick: (String) -> Unit,
    refreshTick: Int = 0,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val channels = viewModel.liveChannels.collectAsLazyPagingItems()
    val favoriteSlugs by viewModel.favoriteSlugs.collectAsState()

    // Held down on a card. Asked rather than done, the same way dropping one
    // from the favourites list is asked — a held button should never be
    // enough to change what is saved.
    var pendingFavorite by remember { mutableStateOf<LiveChannel?>(null) }
    val refreshState = channels.loadState.refresh

    // Rail's Home press while already here doubles as pull-to-refresh.
    LaunchedEffect(refreshTick) {
        if (refreshTick > 0) {
            viewModel.dropCachedPages()
            channels.refresh()
        }
    }

    // Without this the remote lands on the rail with nothing selected in the
    // grid, so arrow keys have nowhere to travel and the app feels frozen.
    // Keyed on the error flag too: with cached items a failed refresh keeps
    // itemCount > 0, so a successful retry must re-trigger the focus request
    // when ErrorState leaves composition.
    val gridFocus = rememberGridFocus()
    val hasItems = channels.itemCount > 0
    val showsError = refreshState is LoadState.Error
    // Keyed on the dialog closing too: answering it leaves nothing focused,
    // and focus then falls to the rail — the very thing the grid's focus
    // memory exists to prevent.
    LaunchedEffect(hasItems, showsError, pendingFavorite == null) {
        if (hasItems && !showsError && pendingFavorite == null) gridFocus.restore()
    }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when {
            refreshState is LoadState.Error -> {
                ErrorState(
                    message = "Yayınlar yüklenemedi",
                    onRetry = { channels.retry() },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            refreshState is LoadState.Loading && channels.itemCount == 0 -> {
                LoadingState(
                    "Yayınlar yükleniyor",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            refreshState is LoadState.NotLoading && channels.itemCount == 0 -> {
                EmptyState(
                    "Şu anda yayın bulunamadı",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = LiveChannelGridCells,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(count = channels.itemCount, key = channels.itemKey { it.slug }) { index ->
                        val channel = channels[index]
                        if (channel != null) {
                            LiveChannelCard(
                                channel = channel,
                                onClick = { onChannelClick(channel.slug) },
                                onLongClick = { pendingFavorite = channel },
                                isFavorite = channel.slug in favoriteSlugs,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(gridFocus.itemModifier(index, channels.itemCount)),
                            )
                        }
                    }

                    // The next page's state, as a row at the end of the grid.
                    // Without it a failed append just stops the grid growing
                    // with nothing said and no way to ask again.
                    when (channels.loadState.append) {
                        is LoadState.Loading -> item(
                            key = "append_loading",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            AppendLoadingRow()
                        }
                        is LoadState.Error -> item(
                            key = "append_error",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            AppendErrorRow(onRetry = { channels.retry() })
                        }
                        else -> Unit
                    }
                }
            }
        }

        // Pressing Ana Sayfa while already here reloads the feed. With cards
        // already on screen there was nothing to show for it, so the press
        // looked like it had done nothing at all. The grid stays up and keeps
        // its focus; only this says work is happening.
        if (refreshState is LoadState.Loading && channels.itemCount > 0) {
            LoadingPill(
                "Yenileniyor",
                modifier = Modifier.align(Alignment.TopEnd).padding(24.dp),
            )
        }

        pendingFavorite?.let { channel ->
            val isFavorite = channel.slug in favoriteSlugs
            ConfirmDialog(
                title = channel.broadcasterName,
                message = if (isFavorite) "Favorilerden çıkarılsın mı?" else "Favorilere eklensin mi?",
                confirmLabel = if (isFavorite) "Favorilerden Çıkar" else "Favorilere Ekle",
                onConfirm = {
                    viewModel.toggleFavorite(channel)
                    pendingFavorite = null
                },
                onDismiss = { pendingFavorite = null },
            )
        }
    }
}
